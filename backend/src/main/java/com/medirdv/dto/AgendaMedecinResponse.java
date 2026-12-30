package com.medirdv.dto;

import java.util.List;

/**
 * Agenda du médecin connecté (M2, sprint S5) : rendez-vous actifs sur un jour
 * ou une semaine, avec le fuseau de la clinique pour l'affichage local (RG-13).
 *
 * Seuls les rendez-vous du médecin du jeton sont renvoyés (RG-12), et seuls
 * les statuts actifs (RESERVE, CONFIRME, ARRIVE) figurent dans la grille : un
 * rendez-vous annulé, absent ou terminé n'occupe aucun créneau.
 *
 * @param fuseau     Fuseau IANA de la clinique.
 * @param dateDebut  Premier jour affiché (date locale {@code AAAA-MM-JJ}).
 * @param dateFin    Dernier jour affiché (inclus).
 * @param vue        {@code JOUR} ou {@code SEMAINE}.
 * @param rendezVous Rendez-vous actifs, triés par début croissant.
 */
public record AgendaMedecinResponse(String fuseau, String dateDebut, String dateFin, String vue,
		List<RendezVousResponse> rendezVous) {
}
