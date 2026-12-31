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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marquage des statuts d'un rendez-vous par le secrétariat (SE2 et SE3,
 * sprint S5) : arrivée puis absence.
 *
 * Règles couvertes :
 * - RG-04 : seul un rendez-vous RESERVE ou CONFIRME passe à ARRIVE ou à
 *   ABSENT ; les autres statuts sont refusés avec la référence de la règle ;
 * - RG-07 : ARRIVE n'est posé que le jour du rendez-vous (fuseau de la
 *   clinique) ; ABSENT en plus seulement <strong>après</strong> l'heure de
 *   début de ce même jour ;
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
