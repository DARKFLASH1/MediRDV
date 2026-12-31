package com.medirdv.dto;

import java.util.List;

/**
 * Tableau du jour du secrétariat (SE1, sprint S5) : les rendez-vous de la
 * journée pour <strong>tous</strong> les médecins (RG-12 : le secrétariat gère
 * les rendez-vous de tous les médecins), triés par heure par le serveur.
 *
 * Tous les statuts y figurent — y compris annulés, absents et terminés — car
 * le secrétariat doit voir le déroulé complet de la journée ; le filtre par
 * statut est un paramètre de l'endpoint. Les instants restent en UTC
 * (RG-13), le client les affiche dans le fuseau renvoyé ici.
 *
 * @param fuseau       Fuseau IANA de la clinique, pour l'affichage local.
 * @param date         Date locale du tableau, {@code AAAA-MM-JJ}.
 * @param rendezVous   Rendez-vous du jour, du plus tôt au plus tard.
 */
public record TableauJourResponse(String fuseau, String date,
		List<RendezVousResponse> rendezVous) {
}
