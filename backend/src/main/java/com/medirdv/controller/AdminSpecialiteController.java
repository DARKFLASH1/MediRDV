package com.medirdv.controller;

import com.medirdv.dto.SpecialiteRequest;
import com.medirdv.dto.SpecialiteResponse;
import com.medirdv.service.SpecialiteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestion du catalogue de spécialités (A3, sprint S3). Toute la classe est
 * protégée par {@code /api/admin/**} → rôle ADMIN (RG-12) : c'est
 * l'administrateur qui maintient le catalogue que les médecins choisissent
 * (A1) et que les patients filtreront (P2, S4).
 */
@RestController
@RequestMapping("/api/admin/specialites")
@Tag(name = "Spécialités",
		description = "Catalogue des spécialités — réservé au rôle ADMIN (RG-12, RG-11)")
public class AdminSpecialiteController {

	private final SpecialiteService specialiteService;

	public AdminSpecialiteController(SpecialiteService specialiteService) {
		this.specialiteService = specialiteService;
	}

	@GetMapping
	@Operation(summary = "Lister les spécialités",
			description = "Par ordre alphabétique, pour la création des médecins (A1).")
	public List<SpecialiteResponse> lister() {
		return specialiteService.lister();
	}

	@PostMapping
	@Operation(summary = "Créer une spécialité",
			description = "Nom unique quelle que soit la casse (RG-11).")
	public ResponseEntity<SpecialiteResponse> creer(@Valid @RequestBody SpecialiteRequest demande) {
		// 201 Created : la spécialité vient d'être créée.
		return ResponseEntity.status(HttpStatus.CREATED).body(specialiteService.creer(demande));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Renommer une spécialité",
			description = "Même unicité qu'à la création (RG-11) ; les médecins "
					+ "rattachés le restent.")
	public SpecialiteResponse renommer(@PathVariable Long id,
			@Valid @RequestBody SpecialiteRequest demande) {
		return specialiteService.renommer(id, demande);
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Supprimer une spécialité",
			description = "Refusée (RG-11) si au moins un médecin y est rattaché.")
	public ResponseEntity<Void> supprimer(@PathVariable Long id) {
		specialiteService.supprimer(id);
		// 204 No Content : suppression effective, rien à renvoyer.
		return ResponseEntity.noContent().build();
	}
}
