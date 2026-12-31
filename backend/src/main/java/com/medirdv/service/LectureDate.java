package com.medirdv.service;

import com.medirdv.exception.ExceptionMetier;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

/**
 * Lecture d'une date locale de paramètre d'URL ({@code AAAA-MM-JJ}, RG-13) :
 * absente ou vide = aujourd'hui dans le fuseau de la clinique. Partagée par
 * les services qui prennent une date en paramètre, pour que le format attendu
 * et son message d'erreur soient identiques partout.
 */
final class LectureDate {

	private LectureDate() {
	}

	/**
	 * @param date   Date {@code AAAA-MM-JJ}, ou {@code null} / vide pour
	 *               aujourd'hui.
	 * @param fuseau Fuseau de la clinique : sert de défaut et de contexte.
	 * @param horloge Horloge injectable (testable), recentrée sur le fuseau.
	 * @return La date locale demandée.
	 * @throws ExceptionMetier Si le format n'est pas {@code AAAA-MM-JJ}.
	 */
	static LocalDate lire(String date, ZoneId fuseau, Clock horloge) {
		if (date == null || date.isBlank()) {
			return LocalDate.now(horloge.withZone(fuseau));
		}
		try {
			return LocalDate.parse(date.trim());
		} catch (DateTimeParseException e) {
			throw new ExceptionMetier(null, "Date invalide : utilisez le format AAAA-MM-JJ");
		}
	}
}
