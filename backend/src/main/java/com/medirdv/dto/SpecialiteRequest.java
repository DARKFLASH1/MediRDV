package com.medirdv.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Formulaire d'une spécialité (A3, sprint S3). Le nom est
 * le seul champ : c'est le catalogue minimal décrit dans docs/modele-donnees.md.
 *
 * @param nom Nom de la spécialité, unique quelle que soit la casse (RG-11).
 */
public record SpecialiteRequest(
		@NotBlank(message = "Le nom est obligatoire")
		@Size(max = 100, message = "Le nom ne peut pas dépasser 100 caractères")
		String nom) {
}
