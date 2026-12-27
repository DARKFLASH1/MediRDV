package com.medirdv.controller;

import com.medirdv.dto.DisponibiliteRequest;
import com.medirdv.dto.DisponibiliteResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.DisponibiliteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Disponibilités hebdomadaires du médecin connecté (M1, sprint S3). La route
 * est réservée au rôle MEDECIN (RG-12, {@code SecurityConfig}) et l'identifiant
 * du médecin vient <strong>toujours du jeton</strong> ({@code sub}), jamais de
 * l'URL : un médecin ne voit et ne touche que ses propres plages.
 */
@RestController
@RequestMapping("/api/medecin/disponibilites")
@Tag(name = "Disponibilités",
		description = "Plages hebdomadaires du médecin connecté — réservé au rôle MEDECIN "
				+ "(M1, RG-08, RG-09, RG-12)")
public class MedecinDisponibiliteController {

	private final DisponibiliteService disponibiliteService;

	public MedecinDisponibiliteController(DisponibiliteService disponibiliteService) {
		this.disponibiliteService = disponibiliteService;
	}

	@GetMapping
	@Operation(summary = "Lister mes disponibilités",
			description = "Triées par jour puis heure (1 = lundi … 7 = dimanche, heure "
					+ "locale de la clinique, RG-13).")
	public List<DisponibiliteResponse> lister(@AuthenticationPrincipal UtilisateurConnecte connecte) {
		return disponibiliteService.lister(medecinId(connecte));
	}

	@PostMapping
	@Operation(summary = "Ajouter une plage",
			description = "RG-08 : fin strictement après le début, durée au moins égale à "
					+ "une consultation, aucun chevauchement le même jour. Les rendez-vous "
					+ "déjà pris ne sont jamais touchés (RG-09).")
	public ResponseEntity<DisponibiliteResponse> ajouter(
			@Valid @RequestBody DisponibiliteRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		// 201 Created : la plage vient d'être enregistrée.
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(disponibiliteService.ajouter(medecinId(connecte), demande));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Modifier une plage",
			description = "Mêmes contrôles RG-08 qu'à l'ajout (la plage en cours d'édition "
					+ "s'exclut du contrôle). Les rendez-vous déjà pris sont conservés "
					+ "(RG-09).")
	public DisponibiliteResponse modifier(@PathVariable Long id,
			@Valid @RequestBody DisponibiliteRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		return disponibiliteService.modifier(medecinId(connecte), id, demande);
	}

	@DeleteMapping("/{id}")
	@Operation(summary = "Supprimer une plage",
			description = "Seule la plage disparaît : aucun rendez-vous n'est annulé ni "
					+ "modifié (RG-09).")
	public ResponseEntity<Void> supprimer(@PathVariable Long id,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		disponibiliteService.supprimer(medecinId(connecte), id);
		// 204 No Content : suppression effective, rien à renvoyer.
		return ResponseEntity.noContent().build();
	}

	/** Identifiant du médecin = sujet du jeton (RG-12 : jamais dans l'URL). */
	private static Long medecinId(UtilisateurConnecte connecte) {
		if (connecte == null) {
			// Défense en profondeur : la route exige déjà le rôle MEDECIN.
			throw new EchecAuthentification("Authentification requise");
		}
		return connecte.id();
	}
}
