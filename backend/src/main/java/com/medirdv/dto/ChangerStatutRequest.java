package com.medirdv.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Demande de changement de statut d'un rendez-vous par le secrétariat
 * (SE4, sprint S5) : confirmation, clôture ou annulation.
 *
 * Le serveur refuse les valeurs inconnues ainsi que les statuts qui ont leur
 * propre action sur le tableau du jour — ARRIVE et ABSENT, soumis à RG-07 —
 * et applique RG-04 (transitions autorisées) et RG-16 (historisation).
 *
 * @param statut Nouveau souhaité : CONFIRME, TERMINE ou ANNULE.
 */
public record ChangerStatutRequest(
		@NotBlank(message = "Le nouveau statut est obligatoire")
		String statut) {
}
