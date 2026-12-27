package com.medirdv.service;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/**
 * Mot de passe temporaire généré côté serveur (RG-19) : 12 caractères tirés
 * d'un alphabet sans caractère ambigu (pas de O/0, I/1/l) — l'administrateur
 * le recopie à la main pour le transmettre au nouveau collaborateur, la
 * lisibilité compte. Longueur ≥ 8 exigée par RG-20.
 *
 * Composant partagé : les comptes secrétaires (A2) et médecins (A1) reçoivent
 * exactement le même type de mot de passe.
 */
@Component
public class GenerateurMotDePasseTemporaire {

	/** Longueur du mot de passe temporaire (≥ 8 exigés par RG-20). */
	private static final int LONGUEUR_MOT_DE_PASSE = 12;

	/**
	 * Alphabet sans caractère ambigu (pas de O/0, I/1/l) : un administrateur
	 * recopie le mot de passe à la main, la lisibilité compte.
	 */
	private static final String ALPHABET =
			"ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

	private final SecureRandom hasard = new SecureRandom();

	/** Génère un mot de passe temporaire d'au moins 8 caractères (RG-20). */
	public String generer() {
		var caracteres = new StringBuilder(LONGUEUR_MOT_DE_PASSE);
		for (int i = 0; i < LONGUEUR_MOT_DE_PASSE; i++) {
			caracteres.append(ALPHABET.charAt(hasard.nextInt(ALPHABET.length())));
		}
		return caracteres.toString();
	}
}
