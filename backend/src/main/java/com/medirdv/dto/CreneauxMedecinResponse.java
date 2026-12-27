package com.medirdv.dto;

import java.util.List;

/**
 * Profil d'un médecin et ses créneaux libres à venir (P3, sprint S3) :
 * RG-05 (calcul à partir des disponibilités, jamais stocké), RG-13 (heures
 * locales du fuseau de la clinique, instants en UTC).
 *
 * @param medecinId              Identifiant du médecin.
 * @param nom                    Nom du médecin.
 * @param prenom                 Prénom du médecin.
 * @param specialite             Nom de la spécialité rattachée.
 * @param dureeConsultationMinutes Durée fixe d'une consultation (minutes).
 * @param fuseau                 Fuseau IANA de la clinique ({@code Europe/Paris}),
 *                               à donner à l'affichage des instants UTC.
 * @param jours                  Jours ayant au moins un créneau libre, triés.
 *                               Vide = « aucun créneau disponible » (P3).
 */
public record CreneauxMedecinResponse(
		Long medecinId,
		String nom,
		String prenom,
		String specialite,
		int dureeConsultationMinutes,
		String fuseau,
		List<JourCreneauxResponse> jours) {
}
