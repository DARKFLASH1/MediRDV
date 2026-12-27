package com.medirdv.dto;

import com.medirdv.entity.Disponibilite;
import java.time.format.DateTimeFormatter;

/**
 * Plage de disponibilité renvoyée par l'API (M1, sprint S3).
 *
 * @param id           Identifiant de la plage.
 * @param jourSemaine  1 = lundi … 7 = dimanche (RG-13).
 * @param heureDebut   Heure locale au format {@code HH:mm}.
 * @param heureFin     Heure locale au format {@code HH:mm}.
 */
public record DisponibiliteResponse(Long id, int jourSemaine, String heureDebut, String heureFin) {

	/** Format des heures de l'API : celui des champs heure du navigateur. */
	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm");

	public static DisponibiliteResponse depuis(Disponibilite disponibilite) {
		return new DisponibiliteResponse(disponibilite.getId(), disponibilite.getJourSemaine(),
				disponibilite.getHeureDebut().format(FORMAT),
				disponibilite.getHeureFin().format(FORMAT));
	}
}
