package com.medirdv.exception;

/**
 * Conflit de réservation (RG-01 ou RG-03) : le créneau est déjà occupé, que
 * ce soit côté médecin ou côté patient. Répond 409 Conflict avec la règle
 * (ADR 0001).
 */
public class ConflitRendezVous extends RuntimeException {

	private final String codeRegle;

	public ConflitRendezVous(String codeRegle, String message) {
		super(message);
		this.codeRegle = codeRegle;
	}

	public String getCodeRegle() {
		return codeRegle;
	}
}
