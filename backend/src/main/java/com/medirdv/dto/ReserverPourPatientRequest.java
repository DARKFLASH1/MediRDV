package com.medirdv.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Demande de réservation d'un créneau pour un patient choisi par le
 * secrétariat (SE5, sprint S5).
 *
 * Mêmes contrôles que la réservation par le patient (RG-14, RG-15) : le
 * serveur vérifie le créneau complet et calcule la fin à partir de la durée
 * de consultation du médecin.
 *
 * @param patientId Identifiant du patient bénéficiaire, retrouvé par la
 *                  recherche (SE5).
 * @param medecinId Identifiant du médecin choisi.
 * @param debut     Début du créneau, instant UTC ISO-8601.
 * @param motif     Motif de consultation, obligatoire, 255 caractères max (RG-14).
 */
public record ReserverPourPatientRequest(
		@NotNull(message = "Le patient est obligatoire")
		Long patientId,
		@NotNull(message = "Le médecin est obligatoire")
		Long medecinId,
		@NotNull(message = "Le début du créneau est obligatoire")
		Instant debut,
		@NotBlank(message = "Le motif de consultation est obligatoire (RG-14)")
		@Size(max = 255, message = "Le motif fait 255 caractères maximum (RG-14)")
		String motif) {
}
