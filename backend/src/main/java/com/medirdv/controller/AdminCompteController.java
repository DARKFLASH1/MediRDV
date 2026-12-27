package com.medirdv.controller;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.service.CompteAdminService;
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
 * Points d'entrée d'administration des comptes (A2, sprint S2 ; A1 et A4 au
 * S3). Toute la classe est protégée par {@code /api/admin/**} → rôle ADMIN
 * (RG-12), vérifié côté serveur à chaque requête.
 */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Administration",
		description = "Comptes et spécialités — réservé au rôle ADMIN (RG-12)")
public class AdminCompteController {

	private final CompteAdminService compteAdminService;

	public AdminCompteController(CompteAdminService compteAdminService) {
		this.compteAdminService = compteAdminService;
	}

	@PostMapping("/secretaires")
	@Operation(summary = "Créer un compte secrétaire",
			description = "Rôle SECRETAIRE attribué automatiquement. Le mot de passe "
					+ "temporaire généré n'est renvoyé qu'une seule fois (RG-19) ; "
					+ "email unique quelle que soit la casse (RG-10).")
	public ResponseEntity<CompteCreeResponse> creerSecretaire(
			@Valid @RequestBody CreerSecretaireRequest demande) {
		// 201 Created : le compte vient d'être créé.
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(compteAdminService.creerSecretaire(demande));
	}
}
