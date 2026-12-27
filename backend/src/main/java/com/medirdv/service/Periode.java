package com.medirdv.service;

import java.time.Instant;

/**
 * Intervalle {@code [debut, fin[} d'un rendez-vous actif (RG-05).
 *
 * @param debut Inclus.
 * @param fin   Exclue : deux périodes qui se touchent (fin = début d'une
 *              autre) ne se chevauchent pas, comme pour les plages (RG-08).
 */
public record Periode(Instant debut, Instant fin) {

	/** Chevauchement strict : {@code début1 < fin2} ET {@code début2 < fin1}. */
	public boolean chevauche(Instant autreDebut, Instant autreFin) {
		return debut.isBefore(autreFin) && autreDebut.isBefore(fin);
	}
}
