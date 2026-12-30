package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.ConflitRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.PatientRepository;
import com.medirdv.repository.RendezVousRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réservation d'un créneau par un patient (P4, sprint S4).
 *
 * Règles couvertes :
 * - RG-18 / RG-17 : un médecin désactivé ne peut pas être réservé ;
 * - RG-15 : le créneau doit être dans le futur, borné par l'horizon de
 *   réservation (RG-05), entièrement contenu dans une disponibilité du
 *   médecin, aligné sur le découpage de cette disponibilité, et de la durée
 *   exacte de consultation du médecin ;
 * - RG-14 : le motif est obligatoire (validé aussi par le DTO) ;
 * - RG-01 : pas de chevauchement actif pour le médecin ;
 * - RG-03 : pas de chevauchement actif pour le patient, quel que soit le
 *   médecin ;
 * - RG-16 : la création est historisée (ancien statut vide, nouveau RESERVE).
 *
 * Les chevauchements sont vérifiés par l'application pour produire un message
 * clair, mais la garantie en concurrence reste assurée par les contraintes
 * d'exclusion PostgreSQL (ADR 0001, voir {@code ApiExceptionHandler}).
 */
@Service
public class ReservationService {

	static final int LONGUEUR_MAX_MOTIF = 255;

	private final MedecinRepository medecins;
	private final PatientRepository patients;
	private final DisponibiliteRepository disponibilites;
	private final RendezVousRepository rendezVous;
	private final HistoriqueStatutRepository historique;
	private final ZoneId fuseauClinique;
	private final int horizonJours;
	private final Clock horloge;

	public ReservationService(MedecinRepository medecins, PatientRepository patients,
			DisponibiliteRepository disponibilites, RendezVousRepository rendezVous,
			HistoriqueStatutRepository historique, CliniqueProperties clinique,
			ReservationProperties reservation, Clock horloge) {
		this.medecins = medecins;
		this.patients = patients;
		this.disponibilites = disponibilites;
		this.rendezVous = rendezVous;
		this.historique = historique;
		this.fuseauClinique = clinique.zone();
		this.horizonJours = reservation.horizonJours();
		this.horloge = horloge;
	}

	/**
	 * Réserve un créneau pour le patient connecté et renvoie le rendez-vous
	 * créé au statut RESERVE.
	 *
	 * @param patientId Identifiant du patient connecté (vient du jeton).
	 * @param demande   Médecin, début du créneau et motif.
	 */
	@Transactional
	public RendezVousResponse reserver(Long patientId, CreerRendezVousRequest demande) {
		String motif = demande.motif() == null ? "" : demande.motif().trim();
		if (motif.isEmpty() || motif.length() > LONGUEUR_MAX_MOTIF) {
			throw new ExceptionMetier("RG-14",
					"Le motif de consultation est obligatoire (255 caractères max)");
		}

		var medecin = medecins.findById(demande.medecinId())
				.orElseThrow(() -> new RessourceIntrouvable("Médecin introuvable"));
		if (!medecin.getUtilisateur().isActif()) {
			// RG-18 : un médecin désactivé n'apparaît plus dans la recherche
			// (RG-17) et ne peut plus être réservé.
			throw new ExceptionMetier("RG-18",
					"Ce médecin n'accepte pas de réservation : choisissez un autre médecin");
		}

		var patient = patients.findById(patientId)
				.orElseThrow(() -> new ExceptionMetier("RG-12",
						"Seul un patient peut réserver un rendez-vous"));

		Instant debut = demande.debut();
		Instant maintenant = Instant.now(horloge);
		if (!debut.isAfter(maintenant)) {
			throw new ExceptionMetier("RG-15", "Ce créneau est déjà passé");
		}
		Instant limite = maintenant.plus(horizonJours, ChronoUnit.DAYS);
		if (debut.isAfter(limite)) {
			throw new ExceptionMetier("RG-15",
					"Ce créneau dépasse l'horizon de réservation de " + horizonJours + " jours");
		}

		int duree = medecin.getDureeConsultationMinutes();
		Instant fin = debut.plus(duree, ChronoUnit.MINUTES);
		if (!creneauValide(medecin, debut, fin, duree)) {
			throw new ExceptionMetier("RG-15",
					"Ce créneau n'est pas un créneau valide du médecin (hors disponibilité ou non aligné)");
		}

		// RG-01 / RG-03 : vérification applicative pour un message clair ;
		// la contrainte d'exclusion tranche les cas concurrents (ADR 0001).
		var actifs = StatutRendezVous.actifs();
		if (rendezVous.existeChevauchementMedecin(medecin.getId(), debut, fin, actifs)) {
			throw new ConflitRendezVous("RG-01",
					"Ce créneau n'est plus disponible : choisissez-en un autre");
		}
		if (rendezVous.existeChevauchementPatient(patientId, debut, fin, actifs)) {
			throw new ConflitRendezVous("RG-03",
					"Vous avez déjà un rendez-vous sur ce créneau : choisissez-en un autre");
		}

		var nouveau = new RendezVous(medecin, patient, debut, fin, motif,
				StatutRendezVous.RESERVE);
		rendezVous.saveAndFlush(nouveau);
		// RG-16 : la création est la première ligne de l'historique.
		historique.save(new HistoriqueStatut(nouveau, null, StatutRendezVous.RESERVE,
				patient.getUtilisateur()));

		return RendezVousResponse.depuis(nouveau);
	}

	/**
	 * RG-15 : un créneau valide est un créneau que le calcul de RG-05 aurait
	 * proposé — même découpage à partir du début de la plage, même conversion
	 * heure locale → UTC dans le fuseau de la clinique (RG-13), même durée de
	 * consultation. Un créneau non aligné (ex. 09:15 pour une plage 09:00 et
	 * une consultation de 30 min) ou hors plage est donc refusé.
	 */
	private boolean creneauValide(Medecin medecin, Instant debut, Instant fin, int duree) {
		LocalDate date = LocalDate.ofInstant(debut, fuseauClinique);
		int jour = date.getDayOfWeek().getValue();
		for (Disponibilite plage : disponibilites
				.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(medecin.getId())) {
			if (plage.getJourSemaine() != jour) {
				continue;
			}
			long finPlage = plage.getHeureFin().toSecondOfDay();
			LocalTime heure = plage.getHeureDebut();
			while (heure.toSecondOfDay() + duree * 60L <= finPlage) {
				Instant slotDebut = date.atTime(heure).atZone(fuseauClinique).toInstant();
				Instant slotFin = slotDebut.plus(duree, ChronoUnit.MINUTES);
				if (slotDebut.equals(debut)) {
					return slotFin.equals(fin);
				}
				heure = heure.plusMinutes(duree);
			}
		}
		return false;
	}
}
