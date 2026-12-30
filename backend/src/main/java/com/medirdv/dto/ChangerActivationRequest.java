package com.medirdv.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Demande de changement d'état d'un compte (A4, sprint S3) :
 * {@code {"actif": false}} désactive, {@code {"actif": true}} réactive.
 *
 * @param actif {@code false} = désactiver. Champ **exigé** ({@link NotNull}) :
 *              un corps vide interprété comme {@code false} désactiverait un
 *              compte par accident.
 */
public record ChangerActivationRequest(@NotNull Boolean actif) {
}
