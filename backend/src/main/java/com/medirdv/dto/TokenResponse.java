package com.medirdv.dto;

/**
 * Réponse renvoyée après une inscription ou une connexion réussie : le client
 * range {@code token} dans le localStorage et l'envoie dans l'en-tête
 * {@code Authorization} (ADR 0002 et ADR 0003). {@code expireDansSecondes}
 * permet au client d'afficher ou de forcer une reconnexion à terme.
 *
 * @param motDePasseTemporaire {@code true} si le compte vient d'être créé par
 *                            un administrateur (RG-19) : le client affiche
 *                            alors l'écran de changement de mot de passe au
 *                            lieu d'une page qui serait refusée en 423.
 */
public record TokenResponse(
		String token,
		String type,
		long expireDansSecondes,
		String role,
		String nom,
		String prenom,
		boolean motDePasseTemporaire) {

	public static TokenResponse bearer(String token, long expireDansSecondes, String role,
			String nom, String prenom, boolean motDePasseTemporaire) {
		return new TokenResponse(token, "Bearer", expireDansSecondes, role, nom, prenom,
				motDePasseTemporaire);
	}
}
