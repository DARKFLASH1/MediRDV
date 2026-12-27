package com.medirdv.controller;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerMedecinRequest;
import com.medirdv.dto.MedecinResponse;
import com.medirdv.service.MedecinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Comptes médecins (A1, sprint S3). Toute la classe est protégée par
 * {@code /api/admin/**} → rôle ADMIN (RG-12) : c'est l'administrateur qui
 * ouvre l'accès à l'agenda, avec un mot de passe temporaire (RG-19).
 */
@RestController
@RequestMapping("/api/admin/medecins")
@Tag(name = "Médecins",
		description = "Comptes médecins et liste — réservé au rôle ADMIN (RG-12, RG-19)")
public class AdminMedecinController {

	private final MedecinService medecinService;

	public AdminMedecinController(MedecinService medecinService) {
		this.medecinService = medecinService;
	}

	@GetMapping
	@Operation(summary = "Lister les médecins",
			description = "Compte, spécialité et durée de consultation de chaque médecin.")
	public List<MedecinResponse> lister() {
		return medecinService.lister();
	}

	@PostMapping
	@Operation(summary = "Créer un compte médecin",
			description = "Email unique (RG-10), spécialité existante du catalogue (A3), "
					+ "durée de 30 min par défaut. Renvoie le mot de passe temporaire "
					+ "une seule fois (RG-19).")
	public ResponseEntity<CompteCreeResponse> creer(@Valid @RequestBody CreerMedecinRequest demande) {
		// 201 Created : le compte vient d'être créé.
		return ResponseEntity.status(HttpStatus.CREATED).body(medecinService.creer(demande));
	}
}
