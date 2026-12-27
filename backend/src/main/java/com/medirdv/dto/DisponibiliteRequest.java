package com.medirdv.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Formulaire d'une plage de disponibilité (M1, sprint S3).
 *
 * Les heures sont des chaînes {@code HH:mm} (format des champs
 * {@code <input type="time">} du navigateur) : le format est validé ici, la
 * conversion et les règles métier (RG-08) sont le fait du service.
 *
 * @param jourSemaine Jour de la semaine, 1 = lundi … 7 = dimanche (RG-13).
 * @param heureDebut  Heure de début locale au format {@code HH:mm}.
 * @param heureFin    Heure de fin locale au format {@code HH:mm}.
 */
public record DisponibiliteRequest(
		@NotNull(message = "Le jour de la semaine est obligatoire")
		@Min(value = 1, message = "Le jour va de 1 (lundi) à 7 (dimanche)")
		@Max(value = 7, message = "Le jour va de 1 (lundi) à 7 (dimanche)")
		Integer jourSemaine,
		@NotBlank(message = "L'heure de début est obligatoire")
		@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$",
				message = "L'heure de début doit être au format HH:mm")
		String heureDebut,
		@NotBlank(message = "L'heure de fin est obligatoire")
		@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][0-9]$",
				message = "L'heure de fin doit être au format HH:mm")
		String heureFin) {
}
