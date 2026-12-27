package com.medirdv.dto;

import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * Créneau libre proposé à un patient (P3, sprint S3) : un intervalle
 * {@code [debut, fin[} exprimé en <strong>UTC</strong> (RG-13 — les instants
 * sont stockés et échangés en UTC). L'affichage se fait dans le fuseau de la
 * clinique, renvoyé par {@link CreneauxMedecinResponse#fuseau()}.
 *
 * @param debut Début inclus, ISO-8601 UTC ({@code 2027-01-04T08:00:00Z}).
 * @param fin   Fin exclue, ISO-8601 UTC.
 */
public record CreneauResponse(String debut, String fin) {

	private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_INSTANT;

	public static CreneauResponse de(Instant debut, Instant fin) {
		return new CreneauResponse(ISO_UTC.format(debut), ISO_UTC.format(fin));
	}
}
