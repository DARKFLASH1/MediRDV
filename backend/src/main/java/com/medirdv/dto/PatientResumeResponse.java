package com.medirdv.dto;

import com.medirdv.entity.Patient;

/**
 * Fiche courte d'un patient retrouvé par la recherche du secrétariat
 * (SE5, sprint S5) : nom, prénom, email et téléphone suffisent à identifier
 * l'appelant. Aucune donnée de compte (mot de passe, rôle, statut) n'est
 * exposée (RG-12).
 *
 * @param id        Identifiant du patient (= identifiant de son compte).
 * @param nom       Nom de famille.
 * @param prenom    Prénom.
 * @param email     Email du compte, unique (RG-10) — critère de recherche.
 * @param telephone Téléphone, exigé à l'inscription (P1).
 */
public record PatientResumeResponse(Long id, String nom, String prenom, String email,
		String telephone) {

	public static PatientResumeResponse depuis(Patient patient) {
		var compte = patient.getUtilisateur();
		return new PatientResumeResponse(patient.getUtilisateurId(), compte.getNom(),
				compte.getPrenom(), compte.getEmail(), patient.getTelephone());
	}
}
