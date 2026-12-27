package com.medirdv.dto;

import java.util.List;

/**
 * Créneaux libres d'un jour (P3, sprint S3), regroupés par jour local du
 * fuseau de la clinique (RG-13).
 *
 * @param date     Date locale ISO-8601 ({@code 2027-01-04}) dans le fuseau de
 *                 la clinique — c'est le jour affiché au patient.
 * @param creneaux Créneaux de la journée, triés par heure croissante.
 */
public record JourCreneauxResponse(String date, List<CreneauResponse> creneaux) {
}
