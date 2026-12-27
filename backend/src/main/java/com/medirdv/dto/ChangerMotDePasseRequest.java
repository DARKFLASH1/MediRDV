package com.medirdv.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Changement du mot de passe d'un compte connecté (RG-19, sprint S3) : le mot
 * de passe actuel est exigé, l'utilisateur a déjà prouvé qu'il connaissait le
 * secret mais le jeton seul ne suffit pas à le changer.
 *
 * @param motDePasseActuel  Mot de passe en vigueur, vérifié par le serveur.
 * @param nouveauMotDePasse Nouveau mot de passe, 8 caractères minimum (RG-20).
 */
public record ChangerMotDePasseRequest(
		@NotBlank(message = "Le mot de passe actuel est obligatoire")
		String motDePasseActuel,

		@NotBlank(message = "Le nouveau mot de passe est obligatoire")
		@Size(min = 8, max = 255,
				message = "Le nouveau mot de passe doit contenir au moins 8 caractères")
		String nouveauMotDePasse) {
}
