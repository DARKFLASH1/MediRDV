package com.medirdv.dto;

import java.time.Instant;

/**
 * État de l'application renvoyé par {@code GET /api/health}.
 *
 * @param statut     « OK » si l'application et la base répondent, « KO » sinon
 * @param base       détail de la base : « OK » si elle répond, « KO » sinon
 * @param horodatage date et heure de la vérification, stockée en UTC (RG-13)
 */
public record HealthDto(String statut, String base, Instant horodatage) {
}
