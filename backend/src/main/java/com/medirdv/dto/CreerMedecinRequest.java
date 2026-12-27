package com.medirdv.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Formulaire de création d'un compte médecin par un administrateur (A1,
 * sprint S3). Le mot de passe n'y figure pas : il est généré côté serveur
 * (RG-19) et renvoyé une seule fois dans {@link CompteCreeResponse}.
 *
 * @param nom                      Nom du médecin.
 * @param prenom                   Prénom du médecin.
 * @param email                    Email unique, quelle que soit la casse (RG-10).
 * @param specialiteId             Spécialité existante du catalogue (A3) ;
 *                                 un identifiant inconnu refuse la création.
 * @param dureeConsultationMinutes Durée fixe d'une consultation, 30 minutes
 *                                 par défaut (null = défaut, décision 6.1-3).
 */
public record CreerMedecinRequest(
		@NotBlank(message = "Le nom est obligatoire")
		@Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
		String nom,

		@NotBlank(message = "Le prénom est obligatoire")
		@Size(max = 100, message = "Le prénom ne peut pas dépasser 100 caractères")
		String prenom,

		@NotBlank(message = "L'email est obligatoire")
		@Email(message = "L'email n'est pas valide")
		@Size(max = 255, message = "L'email ne peut pas dépasser 255 caractères")
		String email,

		@NotNull(message = "La spécialité est obligatoire")
		Long specialiteId,

		@Min(value = 5, message = "La durée de consultation doit être d'au moins 5 minutes")
		@Max(value = 480, message = "La durée de consultation ne peut pas dépasser 480 minutes (8 h)")
		Integer dureeConsultationMinutes) {
}
