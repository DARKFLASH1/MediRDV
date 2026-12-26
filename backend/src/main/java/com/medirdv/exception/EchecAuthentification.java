package com.medirdv.exception;

/**
 * Échec d'authentification → HTTP 401. Séparée d'« exception métier » pour
 * deux raisons : le statut est différent (401, pas 400) et le message doit
 * rester volontairement vague (P1 : « refusé sans préciser lequel des deux
 * champs est faux »).
 *
 * @param codeRegle « RG-17 » pour un compte désactivé, {@code null} pour des
 *                  identifiants invalides — dans ce cas aucun détail n'est donné.
 */
public class EchecAuthentification extends RuntimeException {

	private final String codeRegle;

	public EchecAuthentification(String message) {
		this(message, null);
	}

	public EchecAuthentification(String message, String codeRegle) {
		super(message);
		this.codeRegle = codeRegle;
	}

	public String getCodeRegle() {
		return codeRegle;
	}
}
