package com.medirdv.security;

import com.medirdv.entity.RoleUtilisateur;

/**
 * Principal authentifié : ce que le {@code SecurityContext} porte après
 * validation du JWT. L'identifiant et l'email serviront aux contrôles de
 * propriété de ressource (RG-12) dès les sprints suivants.
 */
public record UtilisateurConnecte(Long id, String email, RoleUtilisateur role) {

	public String getRoleNom() {
		return role.name();
	}
}
