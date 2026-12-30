package com.medirdv.dto;

import java.util.List;

/**
 * Mes rendez-vous du patient connecté (P7, sprint S4), séparés en deux
 * sections et accompagnés du fuseau de la clinique pour l'affichage local
 * (RG-13).
 *
 * Sont « à venir » les rendez-vous non clos (RESERVE, CONFIRME, ARRIVE) dont
 * la fin est postérieure à maintenant, triés du plus proche au plus lointain.
 * Les autres (TERMINE, ANNULE, ABSENT ou déjà terminés dans le temps) sont
 * « passés », triés du plus récent au plus ancien.
 *
 * @param fuseau  Fuseau IANA de la clinique (« Europe/Paris »), RG-13.
 * @param aVenir  Rendez-vous à venir, triés par début croissant.
 * @param passes  Rendez-vous passés, triés par début décroissant.
 */
public record MesRendezVousResponse(String fuseau, List<RendezVousResponse> aVenir,
		List<RendezVousResponse> passes) {
}
