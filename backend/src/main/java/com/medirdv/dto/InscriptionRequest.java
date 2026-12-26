package com.medirdv.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Formulaire d'inscription d'un patient (P1). La validation Bean garantit
 * RG-20 côté serveur, indépendamment du formulaire Angular ; l'unicité de
 * l'email (RG-10) est vérifiée par le service, l'index de la base garantit
 * les cas concurrents.
 */
public record InscriptionRequest(
		@NotBlank(message = "Le nom est obligatoire")
		@Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
		String nom,

		@NotBlank(message = "Le prénom est obligatoire")
		@Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
		String prenom,

		@NotBlank(message = "Le téléphone est obligatoire")
		@Size(max = 20, message = "Le téléphone ne peut pas dépasser 20 caractères")
		String telephone,

		@NotBlank(message = "L'email est obligatoire")
		@Email(message = "L'email n'est pas valide")
		@Size(max = 255, message = "L'email ne peut pas dépasser 255 caractères")
		String email,

		@NotBlank(message = "Le mot de passe est obligatoire")
		@Size(min = 8, max = 72, message = "Le mot de passe doit contenir au moins 8 caractères (RG-20)")
		String motDePasse) {
}
