package com.medirdv.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Formulaire de création d'un compte secrétaire par un administrateur (A2,
 * sprint S2). Le mot de passe n'y figure pas : il est généré côté serveur
 * (RG-19) et renvoyé une seule fois dans {@link CompteCreeResponse}.
 *
 * @param nom    Nom du secrétaire.
 * @param prenom Prénom du secrétaire.
 * @param email  Email unique, quelle que soit la casse (RG-10).
 */
public record CreerSecretaireRequest(
		@NotBlank(message = "Le nom est obligatoire")
		@Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
		String nom,

		@NotBlank(message = "Le prénom est obligatoire")
		@Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
		String prenom,

		@NotBlank(message = "L'email est obligatoire")
		@Email(message = "L'email n'est pas valide")
		@Size(max = 255, message = "L'email ne peut pas dépasser 255 caractères")
		String email) {
}
