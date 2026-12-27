package com.medirdv.exception;

/**
 * Ressource demandée inexistante (identifiant inconnu dans l'URL) → 404 via
 * {@link ApiExceptionHandler}. Séparée de {@link ExceptionMetier} : celle-ci
 * signale une règle métier refusée (400), celle-ci une adresse qui ne mène
 * nulle part.
 */
public class RessourceIntrouvable extends RuntimeException {

	public RessourceIntrouvable(String message) {
		super(message);
	}
}
