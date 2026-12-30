package com.medirdv.controller;

import com.medirdv.dto.ChangerActivationRequest;
import com.medirdv.dto.CompteAdminResponse;
import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.CompteAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

	@GetMapping("/comptes")
	@Operation(summary = "Lister tous les comptes",
			description = "Tous les rôles, désactivés compris (RG-17) : c'est par cette "
					+ "liste qu'on retrouve un compte désactivé pour le réactiver. "
					+ "Aucune donnée d'authentification n'est renvoyée.")
	public List<CompteAdminResponse> listerComptes() {
		return compteAdminService.listerComptes();
	}

	@PatchMapping("/comptes/{id}")
	@Operation(summary = "Désactiver ou réactiver un compte",
			description = "RG-17 : un compte désactivé ne peut plus se connecter, ses "
					+ "données restent consultables. Refus si l'administrateur vise "
					+ "son propre compte, ou si le médecin a des rendez-vous actifs "
					+ "à venir (nombre indiqué dans le message).")
	public CompteAdminResponse changerActivation(@PathVariable Long id,
			@Valid @RequestBody ChangerActivationRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte demandeur) {
		// Le demandeur vient du jeton : jamais d'identifiant déclaré par le
		// client pour le refus « propre compte » (RG-12).
		return compteAdminService.changerActivation(id, demande.actif(), demandeur.id());
	}
}
