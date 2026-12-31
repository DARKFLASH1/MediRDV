package com.medirdv.exception;

import com.medirdv.dto.ErreurDto;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Gestionnaire global des erreurs : chaque réponse d'erreur de l'API a le même
 * format {@link ErreurDto} (message en français + référence de règle quand il y
 * en a une). C'est l'« erronurisation globale des erreurs » exigée par le plan
 * du sprint S2.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger logger = LoggerFactory.getLogger(ApiExceptionHandler.class);

	/** Règle métier violée (RG-10, RG-17…) → 400 avec la référence. */
	@ExceptionHandler(ExceptionMetier.class)
	public ResponseEntity<ErreurDto> regleMetierViolee(ExceptionMetier e) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
				.body(ErreurDto.avecRegle(e.getMessage(), e.getCodeRegle()));
	}

	/** Identifiants refusés → 401, jamais de détail sur le champ fautif (P1). */
	@ExceptionHandler(EchecAuthentification.class)
	public ResponseEntity<ErreurDto> echecAuthentification(EchecAuthentification e) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(ErreurDto.avecRegle(e.getMessage(), e.getCodeRegle()));
	}

	/** Identifiant inconnu dans l'URL → 404. */
	@ExceptionHandler(RessourceIntrouvable.class)
	public ResponseEntity<ErreurDto> ressourceIntrouvable(RessourceIntrouvable e) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(ErreurDto.simple(e.getMessage()));
	}

	/** Conflit de réservation (RG-01 ou RG-03) → 409 avec la règle (ADR 0001). */
	@ExceptionHandler(ConflitRendezVous.class)
	public ResponseEntity<ErreurDto> conflitRendezVous(ConflitRendezVous e) {
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ErreurDto.avecRegle(e.getMessage(), e.getCodeRegle()));
	}

	/**
	 * Verrouillage optimiste perdu ({@code @Version} sur {@code RendezVous}) :
	 * deux actions simultanées sur le même rendez-vous (changement de statut,
	 * RG-16) — la base a tranché, rien n'a été écrit. 409 Conflict pour que le
	 * client réaffiche et réessaie, au lieu d'une 500.
	 */
	@ExceptionHandler(OptimisticLockingFailureException.class)
	public ResponseEntity<ErreurDto> verrouOptimistePerdu(OptimisticLockingFailureException e) {
		logger.warn("Verrouillage optimiste perdu : {}", e.getMessage());
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ErreurDto.simple("Ce rendez-vous vient d'être modifié par un autre "
						+ "utilisateur : réaffichez et réessayez"));
	}

	/** Mauvais identifiants détectés par Spring Security → même message vague. */
	@ExceptionHandler(BadCredentialsException.class)
	public ResponseEntity<ErreurDto> mauvaisIdentifiants(BadCredentialsException e) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.body(ErreurDto.simple("Email ou mot de passe incorrect"));
	}

	/** Endpoint atteint avec un rôle insuffisant (RG-12) → 403. */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ErreurDto> accessRefuse(AccessDeniedException e) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN)
				.body(ErreurDto.simple("Accès refusé : votre rôle ne permet pas cette action"));
	}

	/** Champs du formulaire invalides (ex. mot de passe trop court, RG-20) → 400. */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErreurDto> formulaireInvalide(MethodArgumentNotValidException e) {
		var champs = e.getBindingResult().getFieldErrors().stream()
				.map(erreur -> new ErreurDto.ChampInvalid(erreur.getField(), erreur.getDefaultMessage()))
				.collect(Collectors.toList());
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
				.body(new ErreurDto("Certaines informations sont invalides", null, champs));
	}

	/**
	 * Violation de contrainte en base. Le cas attendu est l'index
	 * {@code ux_utilisateur_email} : deux inscriptions simultanées pour le même
	 * email, l'application ne l'avait pas vu (RG-10) — la base tranche, comme la
	 * contrainte d'exclusion le fait pour les rendez-vous (ADR 0001).
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErreurDto> contrainteViolee(DataIntegrityViolationException e) {
		String nomContrainte = e.getMostSpecificCause().getMessage() == null
				? ""
				: e.getMostSpecificCause().getMessage();
		if (nomContrainte.contains("ux_utilisateur_email")) {
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(ErreurDto.avecRegle("Cet email est déjà utilisé", "RG-10"));
		}
		if (nomContrainte.contains("ux_specialite_nom")) {
			// Deux créations de spécialité simultanées pour le même nom
			// (RG-11) : la base tranche, comme pour l'email.
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(ErreurDto.avecRegle("Une spécialité existe déjà avec ce nom", "RG-11"));
		}
		if (nomContrainte.contains("medecin_specialite_id_fkey")) {
			// Course entre le décompte et la suppression (RG-11) : un médecin
			// a été rattaché entre-temps, le RESTRICT de la base tranche.
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(ErreurDto.avecRegle(
							"Cette spécialité est rattachée à un médecin : suppression impossible",
							"RG-11"));
		}
		if (nomContrainte.contains("ex_rdv_medecin_chevauchement")) {
			// Deux réservations simultanées sur le même créneau (ADR 0001,
			// RG-01) : la contrainte d'exclusion tranche, l'application avait
			// laissé passer les deux. 409 Conflict avec la règle.
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(ErreurDto.avecRegle(
							"Ce créneau n'est plus disponible : choisissez-en un autre",
							"RG-01"));
		}
		if (nomContrainte.contains("ex_rdv_patient_chevauchement")) {
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(ErreurDto.avecRegle(
							"Vous avez déjà un rendez-vous sur ce créneau : choisissez-en un autre",
							"RG-03"));
		}
		logger.warn("Violation de contrainte non identifiée : {}", nomContrainte);
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(ErreurDto.simple("L'opération enfreint une contrainte de la base"));
	}

	/** Dernier recours : pas de détail technique fuité au client, tout est journalisé. */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErreurDto> erreurInattendue(Exception e) {
		logger.error("Erreur inattendue", e);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(ErreurDto.simple("Une erreur interne est survenue"));
	}
}
