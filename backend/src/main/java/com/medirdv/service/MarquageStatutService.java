package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.RendezVousRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marquage des statuts d'un rendez-vous par le secrétariat (SE2, SE3 et SE4,
 * sprint S5) : arrivée, absence, puis confirmation, clôture et annulation.
 *
 * Règles couvertes :
 * - RG-04 : seules les transitions du cycle de vie passent — RESERVE ou
 *   CONFIRME → ARRIVE ou ABSENT, RESERVE → CONFIRME, RESERVE ou CONFIRME →
 *   ANNULE, ARRIVE → TERMINE ; tout le reste est refusé avec la liste des
 *   statuts autorisés ;
 * - RG-07 : ARRIVE n'est posé que le jour du rendez-vous (fuseau de la
 *   clinique) ; ABSENT en plus seulement <strong>après</strong> l'heure de
 *   début de ce même jour — ces deux-là passent par leurs actions dédiées,
 *   jamais par {@link #changerStatut} ;
 * - RG-02 : la secrétaire n'est pas soumise au délai de 2 h pour annuler ;
 * - RG-16 : le changement est historisé, le secrétaire connecté étant
 *   l'auteur de la ligne ;
 * - RG-12 : le secrétariat agit sur les rendez-vous de <strong>tous</strong>
 *   les médecins — il n'y a donc pas de filtre par médecin ici.
 *
 * Les contrôles sont pris dans cet ordre : RG-04 (statut), puis RG-07 (jour,
 * puis heure de début pour l'absence) — un rendez-vous d'un autre statut est
 * refusé même s'il est aussi d'un autre jour.
 *
 * Le verrouillage optimiste ({@code @Version} sur {@code RendezVous}) tranche
 * le cas où deux actions toucheraient le même rendez-vous en même temps.
 */
@Service
public class MarquageStatutService {

	private final RendezVousRepository rendezVous;
	private final HistoriqueStatutRepository historique;
	private final UtilisateurRepository utilisateurs;
	private final ZoneId fuseauClinique;
	private final Clock horloge;

	public MarquageStatutService(RendezVousRepository rendezVous,
			HistoriqueStatutRepository historique, UtilisateurRepository utilisateurs,
			CliniqueProperties clinique, Clock horloge) {
		this.rendezVous = rendezVous;
		this.historique = historique;
		this.utilisateurs = utilisateurs;
		this.fuseauClinique = clinique.zone();
		this.horloge = horloge;
	}

	/**
	 * Passe un rendez-vous à ARRIVE et historise le changement (SE2).
	 *
	 * @param secretaireId Identifiant du secrétaire connecté (vient du jeton) :
	 *                     auteur de la ligne d'historique.
	 * @param rendezVousId Rendez-vous à marquer arrivé.
	 */
	@Transactional
	public RendezVousResponse marquerArrive(Long secretaireId, Long rendezVousId) {
		var rdv = chargerRendezVous(rendezVousId);
		var ancienStatut = exigerStatutMarquable(rdv, "arrivé");

		// RG-07 : uniquement le jour du rendez-vous, fuseau de la clinique.
		var jourRendezVous = jourDuRendezVous(rdv);
		if (!jourRendezVous.equals(aujourdhui())) {
			throw new ExceptionMetier("RG-07",
					"L'arrivée ne peut être marquée que le jour du rendez-vous "
							+ "(jour du rendez-vous : " + jourRendezVous + ")");
		}

		return marquer(rdv, ancienStatut, StatutRendezVous.ARRIVE, secretaireId);
	}

	/**
	 * Passe un rendez-vous à ABSENT et historise le changement (SE3).
	 *
	 * @param secretaireId Identifiant du secrétaire connecté (vient du jeton) :
	 *                     auteur de la ligne d'historique.
	 * @param rendezVousId Rendez-vous à marquer absent.
	 */
	@Transactional
	public RendezVousResponse marquerAbsent(Long secretaireId, Long rendezVousId) {
		var rdv = chargerRendezVous(rendezVousId);
		var ancienStatut = exigerStatutMarquable(rdv, "absent");

		// RG-07 : le jour du rendez-vous…
		var jourRendezVous = jourDuRendezVous(rdv);
		if (!jourRendezVous.equals(aujourdhui())) {
			throw new ExceptionMetier("RG-07",
					"L'absence ne peut être marquée que le jour du rendez-vous "
							+ "(jour du rendez-vous : " + jourRendezVous + ")");
		}
		// RG-07 : … et seulement après son heure de début.
		if (!Instant.now(horloge).isAfter(rdv.getDebut())) {
			throw new ExceptionMetier("RG-07",
					"L'absence ne peut être marquée qu'après l'heure de début du "
							+ "rendez-vous (début : "
							+ rdv.getDebut().atZone(fuseauClinique) + ")");
		}

		return marquer(rdv, ancienStatut, StatutRendezVous.ABSENT, secretaireId);
	}

	/**
	 * Applique un nouveau statut choisi par le secrétariat (SE4) : CONFIRME,
	 * TERMINE ou ANNULE.
	 *
	 * Règles couvertes, dans cet ordre :
	 * - valeurs inconnues et statuts à action dédiée (ARRIVE, ABSENT) refusés
	 *   avant RG-04 — ces deux-là passent par {@link #marquerArrive} et
	 *   {@link #marquerAbsent}, seuls garants de RG-07 ;
	 * - RG-04 : la transition doit figer le cycle de vie, sinon refus avec la
	 *   liste des statuts autorisés depuis l'état actuel ;
	 * - RG-02 : <strong>la secrétaire n'est pas soumise au délai de 2 h</strong> —
	 *   l'annulation est acceptée même pour un rendez-vous imminent ;
	 * - RG-16 : le changement est historisé, le secrétaire connecté étant
	 *   l'auteur de la ligne.
	 *
	 * @param secretaireId  Identifiant du secrétaire connecté (vient du jeton) :
	 *                      auteur de la ligne d'historique.
	 * @param rendezVousId  Rendez-vous à faire évoluer.
	 * @param statutDemande Nouveau statut sous forme de texte, ex. « CONFIRME ».
	 */
	@Transactional
	public RendezVousResponse changerStatut(Long secretaireId, Long rendezVousId,
			String statutDemande) {
		StatutRendezVous cible = lireStatutDemande(statutDemande);
		var rdv = chargerRendezVous(rendezVousId);
		StatutRendezVous ancienStatut = rdv.getStatut();

		// RG-04 : la transition doit être inscrite dans le cycle de vie.
		var autorisees = transitionsAutorisees(ancienStatut);
		if (!autorisees.contains(cible)) {
			throw new ExceptionMetier("RG-04",
					"Transition interdite : " + ancienStatut + " → " + cible
							+ ". Depuis " + ancienStatut + ", "
							+ (autorisees.isEmpty() ? "aucun changement de statut n'est autorisé "
									+ "(état final)"
									: "les statuts autorisés sont : " + join(autorisees)));
		}

		return marquer(rdv, ancienStatut, cible, secretaireId);
	}

	/**
	 * Valide la valeur reçue : les statuts inconnus sont refusés, de même que
	 * ARRIVE et ABSENT, qui ont leur propre action (RG-07).
	 */
	private StatutRendezVous lireStatutDemande(String statutDemande) {
		if (statutDemande == null || statutDemande.isBlank()) {
			throw new ExceptionMetier(null, "Le nouveau statut est obligatoire");
		}
		StatutRendezVous cible;
		try {
			cible = StatutRendezVous.valueOf(statutDemande.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			throw new ExceptionMetier(null,
					"Statut invalide : utilisez CONFIRME, TERMINE ou ANNULE");
		}
		if (cible == StatutRendezVous.ARRIVE || cible == StatutRendezVous.ABSENT) {
			throw new ExceptionMetier(null,
					"Le statut " + cible + " se pose avec l'action dédiée du tableau du "
							+ "jour (RG-07) : « Arrivé » pour l'arrivée, « Absent » pour l'absence");
		}
		return cible;
	}

	/** RG-04 : transitions autorisées depuis chaque état ; le reste est refusé. */
	private static Set<StatutRendezVous> transitionsAutorisees(StatutRendezVous depuis) {
		return switch (depuis) {
			case RESERVE -> EnumSet.of(StatutRendezVous.CONFIRME, StatutRendezVous.ARRIVE,
					StatutRendezVous.ABSENT, StatutRendezVous.ANNULE);
			case CONFIRME -> EnumSet.of(StatutRendezVous.ARRIVE, StatutRendezVous.ABSENT,
					StatutRendezVous.ANNULE);
			case ARRIVE -> EnumSet.of(StatutRendezVous.TERMINE);
			// RG-04 : TERMINE, ANNULE et ABSENT sont des états finaux.
			case TERMINE, ANNULE, ABSENT -> EnumSet.noneOf(StatutRendezVous.class);
		};
	}

	private static String join(Set<StatutRendezVous> statuts) {
		return statuts.stream().map(Enum::name).collect(Collectors.joining(", "));
	}

	private RendezVous chargerRendezVous(Long rendezVousId) {
		return rendezVous.findById(rendezVousId)
				.orElseThrow(() -> new RessourceIntrouvable("Rendez-vous introuvable"));
	}

	/** RG-04 : RESERVE ou CONFIRME, sinon refus avec la référence de la règle. */
	private StatutRendezVous exigerStatutMarquable(RendezVous rdv, String action) {
		StatutRendezVous statut = rdv.getStatut();
		if (statut != StatutRendezVous.RESERVE && statut != StatutRendezVous.CONFIRME) {
			throw new ExceptionMetier("RG-04",
					"Seul un rendez-vous Réservé ou Confirmé peut être marqué " + action
							+ " (statut actuel : " + statut + ")");
		}
		return statut;
	}

	private LocalDate jourDuRendezVous(RendezVous rdv) {
		return rdv.getDebut().atZone(fuseauClinique).toLocalDate();
	}

	private LocalDate aujourdhui() {
		return LocalDate.now(horloge.withZone(fuseauClinique));
	}

	private RendezVousResponse marquer(RendezVous rdv, StatutRendezVous ancienStatut,
			StatutRendezVous nouveauStatut, Long secretaireId) {
		var secretaire = utilisateurs.findById(secretaireId)
				.orElseThrow(() -> new EchecAuthentification("Session invalide"));

		rdv.changerStatut(nouveauStatut);
		rendezVous.save(rdv);
		// RG-16 : le secrétaire connecté est l'auteur du changement.
		historique.save(new HistoriqueStatut(rdv, ancienStatut, nouveauStatut, secretaire));
		return RendezVousResponse.depuis(rdv);
	}
}
