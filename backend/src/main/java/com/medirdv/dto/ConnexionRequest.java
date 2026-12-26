package com.medirdv.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Formulaire de connexion. Aucune contrainte de longueur sur le mot de passe :
 * on ne veut révéler rien sur la forme du mot de passe stocké (voir P1 —
 * « l'accès est refusé sans préciser lequel des deux champs est faux »).
 */
public record ConnexionRequest(
		@NotBlank(message = "L'email est obligatoire")
		@Email(message = "L'email n'est pas valide")
		String email,

		@NotBlank(message = "Le mot de passe est obligatoire")
		String motDePasse) {
}
