package com.medirdv.dto;

/**
 * Réponse renvoyée après une inscription ou une connexion réussie : le client
 * range {@code token} dans le localStorage et l'envoie dans l'en-tête
 * {@code Authorization} (ADR 0002 et ADR 0003). {@code expireDansSecondes}
 * permet au client d'afficher ou de forcer une reconnexion à terme.
 */
public record TokenResponse(
		String token,
		String type,
		long expireDansSecondes,
		String role,
		String nom,
		String prenom) {

	public static TokenResponse bearer(String token, long expireDansSecondes, String role,
			String nom, String prenom) {
		return new TokenResponse(token, "Bearer", expireDansSecondes, role, nom, prenom);
	}
}
