package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreneauxMedecinResponse;
import com.medirdv.dto.CreneauResponse;
import com.medirdv.dto.JourCreneauxResponse;
import com.medirdv.dto.MedecinResumeResponse;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.Medecin;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.MedecinRepository;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultation du catalogue et des créneaux libres (P3, sprint S3 ; recherche
 * P2, sprint S4).
 *
 * Les créneaux sont <strong>calculés à la volée</strong> à partir des
 * disponibilités hebdomadaires du médecin et de sa durée de consultation :
 * rien n'est stocké (RG-05), donc modifier une plage change immédiatement
 * les créneaux proposés, sans jamais toucher à un rendez-vous (RG-09).
 *
 * Règles couvertes :
 * - RG-05 : découpage des plages en créneaux de la durée de consultation,
 *   seuls les créneaux à venir et dans l'horizon de réservation sont
 *   proposés, et un créneau occupé par un rendez-vous actif est retiré —
 *   l'occupation vient du port {@link RendezVousActifs} ;
 * - RG-13 : les plages sont des heures locales de la clinique ; les créneaux
 *   sont convertis en instants UTC (le fuseau est configurable, la
 *   conversion se fait à la volée, heure d'été comprise) ;
 * - RG-12 : n'importe quel compte connecté peut consulter (le serveur exige
 *   une authentification sur {@code /api/medecins}) ; un médecin inconnu
 *   répond 404, sans distinction avec un médecin absent du catalogue ;
 * - P2 (RG-17) : la recherche filtre par spécialité et/ou par une partie du
 *   nom sans tenir compte de la casse ni des accents, et n'affiche jamais un
 *   médecin désactivé.
 */
@Service
public class ProfilMedecinService {

	private final MedecinRepository medecins;
	private final DisponibiliteRepository disponibilites;
	private final RendezVousActifs rendezVousActifs;
	private final ZoneId fuseauClinique;
	private final int horizonJours;
	private final Clock horloge;

	public ProfilMedecinService(MedecinRepository medecins, DisponibiliteRepository disponibilites,
			RendezVousActifs rendezVousActifs, CliniqueProperties clinique,
			ReservationProperties reservation, Clock horloge) {
		this.medecins = medecins;
		this.disponibilites = disponibilites;
		this.rendezVousActifs = rendezVousActifs;
		// Conversion ici : un fuseau invalide fait échouer le démarrage du
		// contexte, pas la première requête.
		this.fuseauClinique = clinique.zone();
		this.horizonJours = reservation.horizonJours();
		this.horloge = horloge;
	}

	/**
	 * Catalogue des médecins actifs (P2, P3), filtré par spécialité exacte et
	 * par une partie du nom (prénom compris), sans tenir compte de la casse ni
	 * des accents. Des deux filtres absents ou vides, la liste est complète.
	 *
	 * @param specialite Nom de la spécialité, ou {@code null}/vide = toutes.
	 * @param nom        Partie du nom ou du prénom, ou {@code null}/vide = tous.
	 */
	@Transactional(readOnly = true)
	public List<MedecinResumeResponse> listerMedecins(String specialite, String nom) {
		String specialiteRecherchee = normaliser(specialite);
		String nomRecherche = normaliser(nom);
		return medecins.listerActifsAvecCompte().stream()
				.filter(medecin -> medecin.getUtilisateur().isActif())
				.filter(medecin -> specialiteRecherchee.isEmpty()
						|| normaliser(medecin.getSpecialite().getNom())
								.equals(specialiteRecherchee))
				.filter(medecin -> nomRecherche.isEmpty()
						|| nomComplet(medecin).contains(nomRecherche))
				.map(MedecinResumeResponse::depuis)
				.toList();
	}

	/** Forme comparable d'un texte : sans accents, sans casse, sans espaces autour. */
	private static String normaliser(String texte) {
		if (texte == null) {
			return "";
		}
		return Normalizer.normalize(texte, Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "")
				.toLowerCase(Locale.ROOT)
				.trim();
	}

	/** Prénom puis nom : « karim benali » comme « benali » retrouvent le médecin. */
	private static String nomComplet(Medecin medecin) {
		var compte = medecin.getUtilisateur();
		return normaliser(compte.getPrenom() + " " + compte.getNom());
	}

	/** Profil du médecin et ses créneaux libres à venir, regroupés par jour. */
	@Transactional(readOnly = true)
	public CreneauxMedecinResponse creneaux(Long medecinId) {
		var medecin = medecins.findById(medecinId)
				.orElseThrow(() -> new RessourceIntrouvable("Médecin introuvable"));
		var compte = medecin.getUtilisateur();
		// RG-17 : un médecin désactivé n'est plus proposé aux patients, même
		// par un lien direct vers son profil.
		if (!compte.isActif()) {
			throw new RessourceIntrouvable("Médecin introuvable");
		}
		var plages = disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(medecinId);

		Instant maintenant = Instant.now(horloge);
		Instant limite = maintenant.plus(horizonJours, ChronoUnit.DAYS);
		// RG-13 : les dates affichées sont celles du fuseau de la clinique.
		LocalDate jourCourant = LocalDate.now(horloge.withZone(fuseauClinique));
		LocalDate dernierJour = LocalDate.ofInstant(limite, fuseauClinique);

		List<Creneau> candidats = candidats(medecin, plages, jourCourant, dernierJour,
				maintenant, limite);

		// RG-05 : on retire les créneaux occupés par un rendez-vous actif. La
		// fenêtre couvre exactement les créneaux générés ; sans candidat, inutile
		// d'interroger le port.
		List<Periode> occupes = candidats.isEmpty() ? List.of()
				: rendezVousActifs.parMedecin(medecinId, candidats.getFirst().debut(),
						candidats.getLast().fin());

		List<CreneauResponse> libres = new ArrayList<>();
		for (Creneau candidat : candidats) {
			if (occupes.stream().noneMatch(periode -> periode.chevauche(candidat.debut(),
					candidat.fin()))) {
				libres.add(CreneauResponse.de(candidat.debut(), candidat.fin()));
			}
		}

		return new CreneauxMedecinResponse(medecin.getId(), compte.getNom(), compte.getPrenom(),
				medecin.getSpecialite().getNom(), medecin.getDureeConsultationMinutes(),
				fuseauClinique.getId(), regrouperParJour(libres));
	}

	/**
	 * Découpage des plages en créneaux (RG-05) : pour chaque jour de l'horizon,
	 * chaque plage du jour est découpée selon la durée de consultation, en
	 * heure locale (RG-13), puis convertie en instant UTC. Seuls les créneaux
	 * strictement à venir et bornés par l'horizon sont retenus.
	 *
	 * @return {@code [debut, fin[} de chaque créneau, triés chronologiquement.
	 */
	private List<Creneau> candidats(Medecin medecin, List<Disponibilite> plages,
			LocalDate jourCourant, LocalDate dernierJour, Instant maintenant, Instant limite) {
		int duree = medecin.getDureeConsultationMinutes();
		List<Creneau> candidats = new ArrayList<>();

		for (LocalDate date = jourCourant; !date.isAfter(dernierJour); date = date.plusDays(1)) {
			// 1 = lundi … 7 = dimanche : la même convention que les plages (RG-13).
			int jour = date.getDayOfWeek().getValue();
			for (Disponibilite plage : plages) {
				if (plage.getJourSemaine() != jour) {
					continue;
				}
				// Comparaison en secondes de la journée : LocalTime.wrappe à
				// minuit, une plage de fin de soirée bouclerait sinon.
				long finPlage = plage.getHeureFin().toSecondOfDay();
				LocalTime heure = plage.getHeureDebut();
				while (heure.toSecondOfDay() + duree * 60L <= finPlage) {
					Instant debut = date.atTime(heure).atZone(fuseauClinique).toInstant();
					if (debut.isAfter(maintenant) && !debut.isAfter(limite)) {
						candidats.add(new Creneau(debut, debut.plus(duree, ChronoUnit.MINUTES)));
					}
					heure = heure.plusMinutes(duree);
				}
			}
		}
		candidats.sort(Comparator.comparing(Creneau::debut));
		return candidats;
	}

	/** Jours ayant au moins un créneau, triés chronologiquement (RG-13). */
	private List<JourCreneauxResponse> regrouperParJour(List<CreneauResponse> creneaux) {
		Map<LocalDate, List<CreneauResponse>> parJour = new LinkedHashMap<>();
		for (var creneau : creneaux) {
			LocalDate date = LocalDate.ofInstant(Instant.parse(creneau.debut()), fuseauClinique);
			parJour.computeIfAbsent(date, clé -> new ArrayList<>()).add(creneau);
		}
		return parJour.entrySet().stream()
				.map(entree -> new JourCreneauxResponse(entree.getKey().toString(), entree.getValue()))
				.toList();
	}

	/** Créneau calculé, avant conversion en DTO. */
	private record Creneau(Instant debut, Instant fin) {
	}
}
