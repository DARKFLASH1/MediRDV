package com.medirdv.exception;

/**
 * Règle métier violée (RG-10, RG-17…). Levée par les services, interceptée par
 * {@link ApiExceptionHandler} qui répond avec un message compréhensible
 * <em>et</em> la référence de la règle, comme exigé par docs/user-stories.md §4.
 */
public class ExceptionMetier extends RuntimeException {

	private final String codeRegle;

	public ExceptionMetier(String codeRegle, String message) {
		super(message);
		this.codeRegle = codeRegle;
	}

	public String getCodeRegle() {
		return codeRegle;
	}
}
