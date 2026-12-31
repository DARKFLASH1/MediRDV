package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.MesRendezVousResponse;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.ReporterRendezVousRequest;
import com.medirdv.dto.ReserverPourPatientRequest;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.Patient;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ConflitRendezVous;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.PatientRepository;
import com.medirdv.repository.RendezVousRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Réservation, annulation et report d'un rendez-vous — par un patient
 * (P4, P5 et P6, sprint S4) ou pour un patient choisi par la secrétaire
 * (SE5, sprint S5).
 *
 * Règles couvertes à la réservation pour un patient (SE5) :
 * - RG-12 : le secrétariat agit sur les rendez-vous de tous les médecins ;
 * - le patient doit exister en base (point ouvert 3 : un patient sans
 *   compte n'est pas trouvable, il doit d'abord créer son compte) ;
 * - RG-16 : la création est historisée avec <strong>la secrétaire</strong>
 *   comme auteur, pas le patient.
 *
 * Règles couvertes à la réservation :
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
 * Règles couvertes à l'annulation :
 * - RG-12 : un patient n'annule que ses propres rendez-vous ;
 * - RG-04 : seuls RESERVE et CONFIRME peuvent passer à ANNULE ;
 * - RG-02 : le rendez-vous doit commencer dans au moins 2 h (exactement 2 h
 *   est accepté) ;
 * - RG-16 : le changement est historisé.
 *
 * Règles couvertes au report (RG-06) :
 * - RG-12 : un patient ne reporte que ses propres rendez-vous ;
 * - RG-04 / RG-02 : l'ancien rendez-vous doit être RESERVE ou CONFIRME et
 *   commencer dans au moins 2 h ;
 * - annulation de l'ancien et création du nouveau dans une seule transaction :
 *   le nouveau est validé comme une réservation (RG-15, RG-01, RG-03, RG-18)
 *   et, s'il est refusé, la transaction est annulée — l'ancien reste inchangé ;
 * - RG-16 : l'annulation de l'ancien et la création du nouveau sont tracées.
 *
 * Règles couvertes à la consultation (P7, RG-12, RG-13) :
 * - un patient ne voit que ses propres rendez-vous ;
 * - les rendez-vous sont séparés en à venir et passés, et le fuseau de la
 *   clinique est renvoyé pour l'affichage en heure locale.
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
	private final UtilisateurRepository utilisateurs;
	private final ZoneId fuseauClinique;
	private final int horizonJours;
	private final int delaiAnnulationHeures;
	private final Clock horloge;

	public ReservationService(MedecinRepository medecins, PatientRepository patients,
			DisponibiliteRepository disponibilites, RendezVousRepository rendezVous,
			HistoriqueStatutRepository historique, UtilisateurRepository utilisateurs,
			CliniqueProperties clinique, ReservationProperties reservation, Clock horloge) {
		this.medecins = medecins;
		this.patients = patients;
		this.disponibilites = disponibilites;
		this.rendezVous = rendezVous;
		this.historique = historique;
		this.utilisateurs = utilisateurs;
		this.fuseauClinique = clinique.zone();
		this.horizonJours = reservation.horizonJours();
		this.delaiAnnulationHeures = reservation.delaiAnnulationHeures();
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
		String motif = normaliserMotif(demande.motif());

		var medecin = chargerMedecinActif(demande.medecinId());
		var patient = patients.findById(patientId)
				.orElseThrow(() -> new ExceptionMetier("RG-12",
						"Seul un patient peut réserver un rendez-vous"));
		return enregistrerReservation(medecin, patient, demande.debut(), motif,
				patient.getUtilisateur());
	}

	/**
	 * Réserve un créneau pour un patient choisi par le secrétariat (SE5,
	 * sprint S5) : mêmes contrôles que la réservation par le patient
	 * (RG-14, RG-15, RG-01, RG-03, RG-18), mais le patient est celui de la
	 * demande et l'auteur de la ligne d'historique est la secrétaire
	 * connectée (RG-16).
	 *
	 * @param secretaireId Identifiant du secrétaire connecté (vient du jeton).
	 * @param demande      Patient, médecin, début du créneau et motif.
	 */
	@Transactional
	public RendezVousResponse reserverPourPatient(Long secretaireId,
			ReserverPourPatientRequest demande) {
		String motif = normaliserMotif(demande.motif());

		var medecin = chargerMedecinActif(demande.medecinId());
		var patient = patients.findById(demande.patientId())
				.orElseThrow(() -> new RessourceIntrouvable("Patient introuvable"));
		var secretaire = utilisateurs.findById(secretaireId)
				.orElseThrow(() -> new EchecAuthentification("Session invalide"));
		return enregistrerReservation(medecin, patient, demande.debut(), motif, secretaire);
	}

	/**
	 * Annule un rendez-vous du patient connecté (P5, sprint S4).
	 *
	 * Un rendez-vous appartenant à un autre patient est traité comme
	 * introuvable (RG-12, 404) pour ne pas révéler son existence. Le statut
	 * passe à ANNULE — le créneau redevient libre (RG-05) — et le changement
	 * est historisé (RG-16).
	 *
	 * @param patientId      Identifiant du patient connecté (vient du jeton).
	 * @param rendezVousId   Rendez-vous à annuler.
	 */
	@Transactional
	public RendezVousResponse annuler(Long patientId, Long rendezVousId) {
		var rdv = chargerRendezVousDuPatient(patientId, rendezVousId);
		verifierModifiable(rdv, "annulé", "Annulation");

		// RG-04 : seuls RESERVE et CONFIRME peuvent être annulés ; ANNULE,
		// ARRIVE, TERMINE et ABSENT sont refusés (vérifié avant RG-02 pour
		// qu'un rendez-vous déjà clos ne soit pas masqué par la règle des 2 h).
		// RG-02 : début − maintenant ≥ 2 h ; à exactement 2 h, accepté.
		StatutRendezVous ancienStatut = rdv.getStatut();
		rdv.changerStatut(StatutRendezVous.ANNULE);
		rendezVous.save(rdv);
		// RG-16 : l'annulation est historisée avec le patient comme auteur.
		historique.save(new HistoriqueStatut(rdv, ancienStatut, StatutRendezVous.ANNULE,
				rdv.getPatient().getUtilisateur()));
		return RendezVousResponse.depuis(rdv);
	}

	/**
	 * Reporte un rendez-vous du patient connecté sur un nouveau créneau (P6,
	 * sprint S4, RG-06).
	 *
	 * L'ancien rendez-vous passe à ANNULE et le nouveau est créé au statut
	 * RESERVE avec le motif d'origine, dans une seule transaction. L'ancien
	 * est annulé et vidé en base avant de valider le nouveau : son propre
	 * créneau ne compte donc pas comme un chevauchement, même en cas de
	 * changement de médecin. Si le nouveau créneau est refusé (invalide,
	 * pris, chevauchement avec un autre rendez-vous du patient, médecin
	 * désactivé), l'exception annule la transaction et l'ancien rendez-vous
	 * reste inchangé.
	 *
	 * @param patientId    Identifiant du patient connecté (vient du jeton).
	 * @param rendezVousId Ancien rendez-vous à reporter.
	 * @param demande      Nouveau médecin et début du nouveau créneau.
	 */
	@Transactional
	public RendezVousResponse reporter(Long patientId, Long rendezVousId,
			ReporterRendezVousRequest demande) {
		var ancien = chargerRendezVousDuPatient(patientId, rendezVousId);
		verifierModifiable(ancien, "reporté", "Report");

		// RG-04 / RG-02 vérifiés sur l'ancien rendez-vous : il doit être
		// RESERVE ou CONFIRME et commencer dans au moins 2 h (exactement 2 h
		// accepté).
		StatutRendezVous ancienStatut = ancien.getStatut();
		ancien.changerStatut(StatutRendezVous.ANNULE);
		// Flush pour que la contrainte d'exclusion et les contrôles de
		// chevauchement ne voient plus l'ancien créneau occupé.
		rendezVous.saveAndFlush(ancien);

		var medecin = chargerMedecinActif(demande.medecinId());
		var patient = ancien.getPatient();
		// Le motif d'origine est conservé ; le nouveau est créé au statut
		// RESERVE et validé comme une réservation complète (RG-15, RG-01,
		// RG-03, RG-16). Toute exception ici annule la transaction, y compris
		// l'annulation de l'ancien rendez-vous.
		var reponse = enregistrerReservation(medecin, patient, demande.debut(),
				ancien.getMotif(), patient.getUtilisateur());
		// RG-16 : l'annulation de l'ancien est historisée avec le patient
		// comme auteur (seulement une fois le nouveau créneau validé).
		historique.save(new HistoriqueStatut(ancien, ancienStatut,
				StatutRendezVous.ANNULE, patient.getUtilisateur()));
		return reponse;
	}

	/**
	 * Liste les rendez-vous du patient connecté (P7, sprint S4) en deux
	 * sections : à venir (réservés, confirmés ou arrivés, non terminés dans
	 * le temps ; du plus proche au plus lointain) et passés (terminés,
	 * annulés, absents ou déjà écoulés ; du plus récent au plus ancien).
	 *
	 * Seuls les rendez-vous du patient du jeton sont lus (RG-12).
	 *
	 * @param patientId Identifiant du patient connecté (vient du jeton).
	 */
	@Transactional(readOnly = true)
	public MesRendezVousResponse lister(Long patientId) {
		Instant maintenant = Instant.now(horloge);
		List<RendezVous> aVenir = new ArrayList<>();
		List<RendezVous> passes = new ArrayList<>();
		for (RendezVous rdv : rendezVous.trouverParPatient(patientId)) {
			(estAVenir(rdv, maintenant) ? aVenir : passes).add(rdv);
		}
		aVenir.sort(Comparator.comparing(RendezVous::getDebut));
		passes.sort(Comparator.comparing(RendezVous::getDebut).reversed());
		return new MesRendezVousResponse(fuseauClinique.getId(),
				aVenir.stream().map(RendezVousResponse::depuis).toList(),
				passes.stream().map(RendezVousResponse::depuis).toList());
	}

	/**
	 * Consulte un rendez-vous du patient connecté (P7). Un rendez-vous
	 * appartenant à un autre patient est traité comme introuvable (RG-12,
	 * 404), comme pour l'annulation et le report.
	 *
	 * @param patientId    Identifiant du patient connecté (vient du jeton).
	 * @param rendezVousId Rendez-vous demandé.
	 */
	@Transactional(readOnly = true)
	public RendezVousResponse consulter(Long patientId, Long rendezVousId) {
		return RendezVousResponse.depuis(chargerRendezVousDuPatient(patientId, rendezVousId));
	}

	private static boolean estAVenir(RendezVous rdv, Instant maintenant) {
		var statut = rdv.getStatut();
		boolean nonClos = statut == StatutRendezVous.RESERVE
				|| statut == StatutRendezVous.CONFIRME
				|| statut == StatutRendezVous.ARRIVE;
		return nonClos && rdv.getFin().isAfter(maintenant);
	}

	/** RG-14 : motif obligatoire, rogné, 255 caractères maximum. */
	private static String normaliserMotif(String motif) {
		String normalise = motif == null ? "" : motif.trim();
		if (normalise.isEmpty() || normalise.length() > LONGUEUR_MAX_MOTIF) {
			throw new ExceptionMetier("RG-14",
					"Le motif de consultation est obligatoire (255 caractères max)");
		}
		return normalise;
	}

	private Medecin chargerMedecinActif(Long medecinId) {
		var medecin = medecins.findById(medecinId)
				.orElseThrow(() -> new RessourceIntrouvable("Médecin introuvable"));
		if (!medecin.getUtilisateur().isActif()) {
			// RG-18 : un médecin désactivé n'apparaît plus dans la recherche
			// (RG-17) et ne peut plus être réservé.
			throw new ExceptionMetier("RG-18",
					"Ce médecin n'accepte pas de réservation : choisissez un autre médecin");
		}
		return medecin;
	}

	/** RG-12 : un rendez-vous d'un autre patient est traité comme introuvable. */
	private RendezVous chargerRendezVousDuPatient(Long patientId, Long rendezVousId) {
		return rendezVous.findById(rendezVousId)
				.filter(existant -> existant.getPatient().getUtilisateurId()
						.equals(patientId))
				.orElseThrow(() -> new RessourceIntrouvable("Rendez-vous introuvable"));
	}

	/**
	 * Contrôles communs à l'annulation et au report : statut RESERVE ou
	 * CONFIRME (RG-04, avant le délai), puis début à au moins 2 h (RG-02,
	 * exactement 2 h accepté).
	 */
	private void verifierModifiable(RendezVous rdv, String participePasse,
			String operation) {
		StatutRendezVous statut = rdv.getStatut();
		if (statut != StatutRendezVous.RESERVE && statut != StatutRendezVous.CONFIRME) {
			throw new ExceptionMetier("RG-04",
					"Seul un rendez-vous RESERVE ou CONFIRME peut être " + participePasse
							+ " (statut actuel : " + statut + ")");
		}
		Instant maintenant = Instant.now(horloge);
		Instant limite = rdv.getDebut().minus(delaiAnnulationHeures, ChronoUnit.HOURS);
		if (maintenant.isAfter(limite)) {
			throw new ExceptionMetier("RG-02",
					operation + " impossible : un rendez-vous ne peut être " + participePasse
							+ " que jusqu'à " + delaiAnnulationHeures
							+ " h avant son début");
		}
	}

	/**
	 * Valide et enregistre un nouveau rendez-vous RESERVE, avec sa ligne de
	 * création dans l'historique (RG-16). Utilisé par la réservation (P4),
	 * le report (P6) et la réservation pour un patient par le secrétariat
	 * (SE5) — l'auteur de la ligne est alors passé par l'appelant.
	 */
	private RendezVousResponse enregistrerReservation(Medecin medecin, Patient patient,
			Instant debut, String motif, Utilisateur auteur) {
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
		if (rendezVous.existeChevauchementPatient(patient.getUtilisateurId(), debut, fin,
				actifs)) {
			throw new ConflitRendezVous("RG-03",
					"Vous avez déjà un rendez-vous sur ce créneau : choisissez-en un autre");
		}

		var nouveau = new RendezVous(medecin, patient, debut, fin, motif,
				StatutRendezVous.RESERVE);
		rendezVous.saveAndFlush(nouveau);
		// RG-16 : la création est la première ligne de l'historique.
		historique.save(new HistoriqueStatut(nouveau, null, StatutRendezVous.RESERVE, auteur));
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
