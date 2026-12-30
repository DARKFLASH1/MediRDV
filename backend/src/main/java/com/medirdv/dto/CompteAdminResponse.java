package com.medirdv.dto;

import com.medirdv.entity.Utilisateur;

/**
 * Fiche d'un compte dans l'espace administrateur (A4, sprint S3) : la liste
 * des comptes sert à désactiver ou réactiver — l'état {@code actif} est donc
 * présent, contrairement aux fiches publiques.
 *
 * Aucune donnée d'authentification (hash, mot de passe temporaire) n'est
 * jamais renvoyée (RG-12, RG-19).
 *
 * @param id     Identifiant du compte.
 * @param email  Email du compte.
 * @param nom    Nom du titulaire.
 * @param prenom Prénom du titulaire.
 * @param role   Rôle du compte (ADMIN, MEDECIN, SECRETAIRE, PATIENT).
 * @param actif  {@code false} = désactivé : ne peut plus se connecter (RG-17).
 */
public record CompteAdminResponse(Long id, String email, String nom, String prenom, String role,
		boolean actif) {

	public static CompteAdminResponse depuis(Utilisateur compte) {
		return new CompteAdminResponse(compte.getId(), compte.getEmail(), compte.getNom(),
				compte.getPrenom(), compte.getRole().name(), compte.isActif());
	}
}
