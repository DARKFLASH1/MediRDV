package com.medirdv.security;

import com.medirdv.entity.RoleUtilisateur;

/**
 * Principal authentifié : ce que le {@code SecurityContext} porte après
 * validation du JWT. L'identifiant et l'email serviront aux contrôles de
 * propriété de ressource (RG-12) dès les sprints suivants.
 *
 * @param motDePasseTemporaire {@code true} tant que le mot de passe généré
 *                            par un administrateur n'a pas été changé : le
 *                            verrou RG-19 refuse alors tout le reste (claim
 *                            posée à l'émission du jeton, ADR 0004).
 */
public record UtilisateurConnecte(Long id, String email, RoleUtilisateur role,
		boolean motDePasseTemporaire) {

	public String getRoleNom() {
		return role.name();
	}
}
