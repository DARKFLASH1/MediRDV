package com.medirdv.service;

import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.RendezVousRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Clôture d'une consultation par le médecin (M3, sprint S5).
 *
 * Règles couvertes :
 * - RG-12 : le médecin ne clôture que SES rendez-vous — l'identifiant vient
 *   toujours du jeton ; un rendez-vous d'un autre médecin est traité comme
 *   introuvable (404), sans révéler son existence, comme côté patient
 *   (annulation, report) ;
 * - RG-04 : seul un rendez-vous au statut ARRIVE peut passer à TERMINE ;
 *   les autres statuts sont refusés avec la référence de la règle ;
 * - RG-16 : le changement de statut est historisé, le médecin connecté étant
 *   l'auteur de la ligne.
 *
 * Le verrouillage optimiste ({@code @Version} sur {@code RendezVous}) tranche
 * le cas où deux actions toucheraient le même rendez-vous en même temps.
 */
@Service
public class ClotureConsultationService {

	private final RendezVousRepository rendezVous;
	private final HistoriqueStatutRepository historique;

	public ClotureConsultationService(RendezVousRepository rendezVous,
			HistoriqueStatutRepository historique) {
		this.rendezVous = rendezVous;
		this.historique = historique;
	}

	/**
	 * Passe un rendez-vous du médecin connecté de ARRIVE à TERMINE et
	 * historise le changement.
	 *
	 * @param medecinId    Identifiant du médecin connecté (vient du jeton).
	 * @param rendezVousId Rendez-vous à clôturer.
	 */
	@Transactional
	public RendezVousResponse terminer(Long medecinId, Long rendezVousId) {
		var rdv = rendezVous.findById(rendezVousId)
				.filter(existant -> existant.getMedecin().getId().equals(medecinId))
				.orElseThrow(() -> new RessourceIntrouvable("Rendez-vous introuvable"));

		// RG-04 : seul ARRIVE peut passer à TERMINE ; RESERVE, CONFIRME,
		// ANNULE, ABSENT et TERMINE déjà sont refusés avec la règle.
		StatutRendezVous ancienStatut = rdv.getStatut();
		if (ancienStatut != StatutRendezVous.ARRIVE) {
			throw new ExceptionMetier("RG-04",
					"Seul un rendez-vous ARRIVE peut être terminé (statut actuel : "
							+ ancienStatut + ")");
		}

		rdv.changerStatut(StatutRendezVous.TERMINE);
		rendezVous.save(rdv);
		// RG-16 : le médecin connecté est l'auteur de la clôture.
		historique.save(new HistoriqueStatut(rdv, ancienStatut, StatutRendezVous.TERMINE,
				rdv.getMedecin().getUtilisateur()));
		return RendezVousResponse.depuis(rdv);
	}
}
