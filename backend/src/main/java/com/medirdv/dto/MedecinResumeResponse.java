package com.medirdv.dto;

import com.medirdv.entity.Medecin;

/**
 * Fiche courte d'un médecin, telle qu'un patient la voit pour choisir
 * (P3, sprint S3). L'email du compte n'y figure pas : c'est une donnée
 * d'administration, jamais exposée hors {@code /api/admin/**} (RG-12).
 *
 * @param id          Identifiant du médecin (= celui du compte).
 * @param nom         Nom du médecin.
 * @param prenom      Prénom du médecin.
 * @param specialite  Nom de la spécialité rattachée.
 */
public record MedecinResumeResponse(Long id, String nom, String prenom, String specialite) {

	public static MedecinResumeResponse depuis(Medecin medecin) {
		var compte = medecin.getUtilisateur();
		return new MedecinResumeResponse(medecin.getId(), compte.getNom(), compte.getPrenom(),
				medecin.getSpecialite().getNom());
	}
}
