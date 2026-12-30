package com.medirdv.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Demande de réservation d'un créneau par un patient (P4, sprint S4).
 *
 * Le patient envoie le début du créneau tel qu'il le voit dans le profil du
 * médecin (instant UTC, RG-13) et son motif. Le serveur vérifie la validité
 * complète du créneau (RG-15) et calcule la fin à partir de la durée de
 * consultation du médecin.
 *
 * @param medecinId Identifiant du médecin choisi.
 * @param debut     Début du créneau, instant UTC ISO-8601.
 * @param motif     Motif de consultation, obligatoire, 255 caractères max (RG-14).
 */
public record CreerRendezVousRequest(
		@NotNull(message = "Le médecin est obligatoire")
		Long medecinId,
		@NotNull(message = "Le début du créneau est obligatoire")
		Instant debut,
		@NotBlank(message = "Le motif de consultation est obligatoire (RG-14)")
		@Size(max = 255, message = "Le motif fait 255 caractères maximum (RG-14)")
		String motif) {
}
