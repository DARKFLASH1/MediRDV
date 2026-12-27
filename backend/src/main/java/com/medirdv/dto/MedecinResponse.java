package com.medirdv.dto;

import com.medirdv.entity.Medecin;

/**
 * Fiche d'un médecin de la clinique (A1, sprint S3), telle que l'administrateur
 * la voit dans son espace.
 *
 * @param id                       Identifiant du médecin (= celui du compte).
 * @param email                    Email du compte.
 * @param nom                      Nom du médecin.
 * @param prenom                   Prénom du médecin.
 * @param specialite               Nom de la spécialité rattachée.
 * @param dureeConsultationMinutes Durée fixe d'une consultation (minutes).
 */
public record MedecinResponse(
		Long id,
		String email,
		String nom,
		String prenom,
		String specialite,
		int dureeConsultationMinutes) {

	public static MedecinResponse depuis(Medecin medecin) {
		var compte = medecin.getUtilisateur();
		return new MedecinResponse(medecin.getId(), compte.getEmail(), compte.getNom(),
				compte.getPrenom(), medecin.getSpecialite().getNom(),
				medecin.getDureeConsultationMinutes());
	}
}
