package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.RendezVousRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marquage d'un patient comme arrivé par le secrétariat (SE2, sprint S5).
 *
 * Règles couvertes :
 * - RG-04 : seul un rendez-vous RESERVE ou CONFIRME passe à ARRIVE ; les
 *   autres statuts sont refusés avec la référence de la règle ;
 * - RG-07 : ARRIVE n'est posé que le jour du rendez-vous, calculé dans le
 *   fuseau de la clinique ;
 * - RG-16 : le changement est historisé, le secrétaire connecté étant
 *   l'auteur de la ligne ;
 * - RG-12 : le secrétariat agit sur les rendez-vous de <strong>tous</strong>
 *   les médecins — il n'y a donc pas de filtre par médecin ici.
 *
 * Le verrouillage optimiste ({@code @Version} sur {@code RendezVous}) tranche
 * le cas où deux actions toucheraient le même rendez-vous en même temps.
 */
@Service
public class MarquageArriveeService {

	private final RendezVousRepository rendezVous;
	private final HistoriqueStatutRepository historique;
	private final UtilisateurRepository utilisateurs;
	private final ZoneId fuseauClinique;
	private final Clock horloge;

	public MarquageArriveeService(RendezVousRepository rendezVous,
			HistoriqueStatutRepository historique, UtilisateurRepository utilisateurs,
			CliniqueProperties clinique, Clock horloge) {
		this.rendezVous = rendezVous;
		this.historique = historique;
		this.utilisateurs = utilisateurs;
		this.fuseauClinique = clinique.zone();
		this.horloge = horloge;
	}

	/**
	 * Passe un rendez-vous à ARRIVE et historise le changement.
	 *
	 * @param secretaireId  Identifiant du secrétaire connecté (vient du jeton) :
	 *                      auteur de la ligne d'historique.
	 * @param rendezVousId  Rendez-vous à marquer arrivé.
	 */
	@Transactional
	public RendezVousResponse marquerArrive(Long secretaireId, Long rendezVousId) {
		var rdv = rendezVous.findById(rendezVousId)
				.orElseThrow(() -> new RessourceIntrouvable("Rendez-vous introuvable"));

		// RG-04 : RESERVE ou CONFIRME → ARRIVE, tout le reste est refusé.
		StatutRendezVous ancienStatut = rdv.getStatut();
		if (ancienStatut != StatutRendezVous.RESERVE
				&& ancienStatut != StatutRendezVous.CONFIRME) {
			throw new ExceptionMetier("RG-04",
					"Seul un rendez-vous Réservé ou Confirmé peut être marqué arrivé "
							+ "(statut actuel : " + ancienStatut + ")");
		}

		// RG-07 : uniquement le jour du rendez-vous, fuseau de la clinique.
		LocalDate jourRendezVous = rdv.getDebut().atZone(fuseauClinique).toLocalDate();
		if (!jourRendezVous.equals(LocalDate.now(horloge.withZone(fuseauClinique)))) {
			throw new ExceptionMetier("RG-07",
					"L'arrivée ne peut être marquée que le jour du rendez-vous "
							+ "(jour du rendez-vous : " + jourRendezVous + ")");
		}

		var secretaire = utilisateurs.findById(secretaireId)
				.orElseThrow(() -> new EchecAuthentification("Session invalide"));

		rdv.changerStatut(StatutRendezVous.ARRIVE);
		rendezVous.save(rdv);
		// RG-16 : le secrétaire connecté est l'auteur du changement.
		historique.save(new HistoriqueStatut(rdv, ancienStatut, StatutRendezVous.ARRIVE,
				secretaire));
		return RendezVousResponse.depuis(rdv);
	}
}
