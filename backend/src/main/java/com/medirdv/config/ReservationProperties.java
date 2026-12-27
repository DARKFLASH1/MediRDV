package com.medirdv.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bornes de la prise de rendez-vous en ligne (RG-05, sprint S3).
 *
 * @param horizonJours Délai maximal de réservation à l'avance, en jours
 *                     (décision : 8 semaines, ADR 0005). Borner le calcul des
 *                     créneaux libres est indispensable : la disponibilité est
 *                     récurrente, sans horizon elle produirait des créneaux
 *                     jusqu'à la fin des temps.
 */
@ConfigurationProperties(prefix = "medirdv.reservation")
public record ReservationProperties(int horizonJours) {
}
