package com.medirdv.dto;

/**
 * Compte créé par un administrateur (A2, sprint S2).
 *
 * {@code motDePasseTemporaire} est le mot de passe **en clair**, affiché une
 * seule fois à l'écran : il n'est jamais stocké ainsi côté serveur (seulement
 * son hash BCrypt), jamais journalisé, et n'apparaît plus dans aucune autre
 * réponse (RG-19).
 *
 * @param id                    Identifiant du compte créé.
 * @param email                 Email du compte.
 * @param nom                   Nom du compte.
 * @param prenom                Prénom du compte.
 * @param role                  Rôle attribué ({@code SECRETAIRE}).
 * @param motDePasseTemporaire  Mot de passe généré, à communiquer une fois.
 */
public record CompteCreeResponse(
		Long id,
		String email,
		String nom,
		String prenom,
		String role,
		String motDePasseTemporaire) {
}
