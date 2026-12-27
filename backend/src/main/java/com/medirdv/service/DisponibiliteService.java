package com.medirdv.service;

import com.medirdv.dto.DisponibiliteRequest;
import com.medirdv.dto.DisponibiliteResponse;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.Medecin;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.MedecinRepository;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Disponibilités hebdomadaires du médecin (M1, sprint S3).
 *
 * Règles couvertes :
 * - RG-08 : la fin est strictement postérieure au début, la plage dure au
 *   moins une consultation du médecin, et elle ne chevauche aucune plage du
 *   même jour — tout refus porte la référence {@code RG-08} ;
 * - RG-12 : on ne manipule que les plages du médecin connecté, dont
 *   l'identifiant vient toujours du jeton (jamais de l'URL) ; une plage
 *   d'un autre médecin est « introuvable » pour soi (aucune fuite) ;
 * - RG-09 : modifier ou supprimer une plage ne touche <strong>jamais</strong>
 *   un rendez-vous — il n'y a aucune cascade en base, et ces opérations ne
 *   concernent que la plage. Le décompte « X rendez-vous concernés » arrive
 *   en S4 avec la table {@code rendez_vous}.
 *
 * Les créneaux ne sont pas stockés ici : on les calcule à partir de ces
 * plages (RG-05, issue #9).
 */
@Service
public class DisponibiliteService {

	private final DisponibiliteRepository disponibilites;
	private final MedecinRepository medecins;

	public DisponibiliteService(DisponibiliteRepository disponibilites, MedecinRepository medecins) {
		this.disponibilites = disponibilites;
		this.medecins = medecins;
	}

	/** Plages du médecin connecté, triées jour puis heure. */
	@Transactional(readOnly = true)
	public List<DisponibiliteResponse> lister(Long medecinId) {
		return disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(medecinId).stream()
				.map(DisponibiliteResponse::depuis)
				.toList();
	}

	@Transactional
	public DisponibiliteResponse ajouter(Long medecinId, DisponibiliteRequest demande) {
		var medecin = medecin(medecinId);
		// RG-08 : refus avant toute écriture.
		valider(medecin, demande, null);
		var enregistree = disponibilites.save(new Disponibilite(medecin, demande.jourSemaine(),
				heure(demande.heureDebut()), heure(demande.heureFin())));
		return DisponibiliteResponse.depuis(enregistree);
	}

	@Transactional
	public DisponibiliteResponse modifier(Long medecinId, Long id, DisponibiliteRequest demande) {
		var medecin = medecin(medecinId);
		var existante = trouver(medecinId, id);
		// RG-08 : la plage en cours d'édition s'exclut du contrôle (RG-12 aussi :
		// appartenir au médecin connecté est vérifié par trouver()).
		valider(medecin, demande, id);
		existante.modifier(demande.jourSemaine(), heure(demande.heureDebut()),
				heure(demande.heureFin()));
		return DisponibiliteResponse.depuis(existante);
	}

	@Transactional
	public void supprimer(Long medecinId, Long id) {
		var existante = trouver(medecinId, id);
		// RG-09 : seule la plage disparaît. Aucun rendez-vous n'est modifié ni
		// supprimé (aucune cascade, docs/modele-donnees.md §3) ; l'avertissement
		// affiché au client le rappelle, le décompte exact viendra en S4.
		disponibilites.delete(existante);
	}

	/** RG-08 : contrôle d'une demande, avant toute écriture. */
	private void valider(Medecin medecin, DisponibiliteRequest demande, Long saufId) {
		LocalTime debut = heure(demande.heureDebut());
		LocalTime fin = heure(demande.heureFin());

		if (!fin.isAfter(debut)) {
			throw new ExceptionMetier("RG-08",
					"L'heure de fin doit être strictement postérieure à l'heure de début");
		}

		int dureePlage = (int) Duration.between(debut, fin).toMinutes();
		int dureeConsultation = medecin.getDureeConsultationMinutes();
		if (dureePlage < dureeConsultation) {
			throw new ExceptionMetier("RG-08", "La plage doit durer au moins " + dureeConsultation
					+ " minutes (la durée d'une consultation)");
		}

		boolean chevauche = saufId == null
				? disponibilites.chevauche(medecin.getId(), demande.jourSemaine(), debut, fin)
				: disponibilites.chevaucheSauf(medecin.getId(), demande.jourSemaine(), debut, fin,
						saufId);
		if (chevauche) {
			throw new ExceptionMetier("RG-08",
					"Cette plage chevauche une plage déjà définie le même jour");
		}
	}

	/** Heure locale du formulaire {@code HH:mm} (le format est déjà validé). */
	private static LocalTime heure(String valeur) {
		return LocalTime.parse(valeur);
	}

	private Medecin medecin(Long medecinId) {
		return medecins.findById(medecinId)
				.orElseThrow(() -> new RessourceIntrouvable("Profil médecin introuvable"));
	}

	/** Plage du médecin connecté seulement (RG-12) : sinon 404, jamais d'indice. */
	private Disponibilite trouver(Long medecinId, Long id) {
		var disponibilite = disponibilites.findById(id)
				.orElseThrow(() -> new RessourceIntrouvable("Disponibilité introuvable"));
		if (!disponibilite.getMedecin().getId().equals(medecinId)) {
			throw new RessourceIntrouvable("Disponibilité introuvable");
		}
		return disponibilite;
	}
}
