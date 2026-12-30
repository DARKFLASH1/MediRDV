package com.medirdv.entity;

import java.util.List;

/**
 * Statuts d'un rendez-vous (RG-04) :
 * {@code RESERVE → CONFIRME → ARRIVE → TERMINE}, avec {@code ANNULE} et
 * {@code ABSENT} possibles depuis {@code RESERVE} ou {@code CONFIRME}.
 *
 * Les statuts <strong>actifs</strong> ({@link #estActif()}) sont ceux qui
 * occupent le créneau et sont protégés par les contraintes d'exclusion
 * (ADR 0001, RG-01 et RG-03). Les statuts inactifs libèrent le créneau.
 */
public enum StatutRendezVous {

	RESERVE,
	CONFIRME,
	ARRIVE,
	TERMINE,
	ANNULE,
	ABSENT;

	/** Vrai si le rendez-vous occupe encore son créneau (RG-01, RG-03, RG-05). */
	public boolean estActif() {
		return this == RESERVE || this == CONFIRME || this == ARRIVE;
	}

	/** Statuts actifs, pour les requêtes de chevauchement et de créneaux. */
	public static List<StatutRendezVous> actifs() {
		return List.of(RESERVE, CONFIRME, ARRIVE);
	}
}
