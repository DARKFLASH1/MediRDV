package com.medirdv.controller;

import com.medirdv.dto.ChangerMotDePasseRequest;
import com.medirdv.dto.ConnexionRequest;
import com.medirdv.dto.InscriptionRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.ChangementMotDePasseService;
import com.medirdv.service.ConnexionService;
import com.medirdv.service.InscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Points d'entrée de l'authentification (P1, sprint S2 ; RG-19 au S3). Les
 * deux connexions renvoient un {@link TokenResponse} : le client le range puis
 * l'envoie dans l'en-tête {@code Authorization} (ADR 0002).
 *
 * {@code PUT /mot-de-passe} est la porte de sortie du verrou RG-19 : la route
 * est dans la liste « hors verrou », un compte avec un mot de passe temporaire
 * peut donc l'appeler — et elle seule.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification",
		description = "Inscription d'un patient, connexion et changement de mot de passe (P1, RG-19)")
public class AuthController {

	private final InscriptionService inscriptionService;
	private final ConnexionService connexionService;
	private final ChangementMotDePasseService changementMotDePasse;

	public AuthController(InscriptionService inscriptionService, ConnexionService connexionService,
			ChangementMotDePasseService changementMotDePasse) {
		this.inscriptionService = inscriptionService;
		this.connexionService = connexionService;
		this.changementMotDePasse = changementMotDePasse;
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
					+ "un compte désactivé est refusé (RG-17). La réponse indique si le "
					+ "mot de passe doit être changé (RG-19).")
	public TokenResponse connecter(@Valid @RequestBody ConnexionRequest demande) {
		return connexionService.connecter(demande);
	}

	@PutMapping("/mot-de-passe")
	@Operation(summary = "Changer son mot de passe",
			description = "Mot de passe actuel exigé, nouveau mot de passe de 8 caractères "
					+ "minimum (RG-20). Obligatoire à la première connexion d'un compte créé "
					+ "par un administrateur : tant que ce n'est pas fait, les autres routes "
					+ "répondent 423 (RG-19). Renvoie un nouveau jeton, dont la claim "
					+ "« temporaire » est tombée.")
	public ResponseEntity<TokenResponse> changerMotDePasse(
			@Valid @RequestBody ChangerMotDePasseRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			// Route « hors verrou » : sans jeton, le principal est absent.
			throw new EchecAuthentification("Authentification requise");
		}
		// 200 : le client remplace son jeton par celui-ci (le verrou se lit
		// dans le jeton, un jeton reste immuable).
		return ResponseEntity.ok(changementMotDePasse.changerMotDePasse(connecte, demande));
	}
}
