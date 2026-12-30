package com.medirdv.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/**
 * Demande de report d'un rendez-vous du patient (P6, sprint S4) : nouveau
 * créneau libre, chez le même médecin ou un autre. Le motif du rendez-vous
 * d'origine est conservé.
 *
 * Le nouveau créneau est validé comme une réservation (RG-15, RG-01, RG-03,
 * RG-18) ; en cas de refus, l'ancien rendez-vous reste inchangé (RG-06).
 *
 * @param medecinId Identifiant du médecin du nouveau créneau.
 * @param debut     Début du nouveau créneau, instant UTC ISO-8601.
 */
public record ReporterRendezVousRequest(
		@NotNull(message = "Le médecin est obligatoire")
		Long medecinId,
		@NotNull(message = "Le début du nouveau créneau est obligatoire")
		Instant debut) {
}
