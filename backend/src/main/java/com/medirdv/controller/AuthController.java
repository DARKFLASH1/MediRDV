package com.medirdv.controller;

import com.medirdv.dto.ConnexionRequest;
import com.medirdv.dto.InscriptionRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.service.ConnexionService;
import com.medirdv.service.InscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Points d'entrée publics de l'authentification (P1, sprint S2). Les deux
 * renvoient un {@link TokenResponse} : le client le range puis l'envoie dans
 * l'en-tête {@code Authorization} pour les routes protégées (ADR 0002).
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification", description = "Inscription d'un patient et connexion (P1)")
public class AuthController {

	private final InscriptionService inscriptionService;
	private final ConnexionService connexionService;

	public AuthController(InscriptionService inscriptionService, ConnexionService connexionService) {
		this.inscriptionService = inscriptionService;
		this.connexionService = connexionService;
	}

	@PostMapping("/inscription")
	@Operation(summary = "Créer un compte patient et se connecter",
			description = "Email unique sans tenir compte de la casse (RG-10), "
					+ "mot de passe d'au moins 8 caractères (RG-20). Renvoie un jeton JWT.")
	public ResponseEntity<TokenResponse> inscrire(@Valid @RequestBody InscriptionRequest demande) {
		// 201 Created : le compte vient d'être créé, le jeton le connecte.
		return ResponseEntity.status(HttpStatus.CREATED).body(inscriptionService.inscrire(demande));
	}

	@PostMapping("/connexion")
	@Operation(summary = "Se connecter",
			description = "Refus identique pour email inconnu et mot de passe faux ; "
					+ "un compte désactivé est refusé (RG-17).")
	public TokenResponse connecter(@Valid @RequestBody ConnexionRequest demande) {
		return connexionService.connecter(demande);
	}
}
