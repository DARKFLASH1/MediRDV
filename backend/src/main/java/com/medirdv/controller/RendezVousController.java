package com.medirdv.controller;

import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rendez-vous du patient (P4, sprint S4). Toute la classe exige le rôle
 * PATIENT (RG-12, {@code SecurityConfig}) : l'identité du patient vient
 * toujours du jeton, jamais du corps de la requête.
 */
@RestController
@RequestMapping("/api/rendez-vous")
@Tag(name = "Rendez-vous",
		description = "Réservation des rendez-vous par le patient (P4, RG-01, RG-03, RG-14, RG-15)")
public class RendezVousController {

	private final ReservationService reservationService;

	public RendezVousController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	@PostMapping
	@Operation(summary = "Réserver un créneau",
			description = "Crée un rendez-vous au statut RESERVE et l'historicise (RG-16). "
					+ "Créneau validé selon RG-15 (futur, dans une disponibilité, aligné, "
					+ "bonne durée) ; motif obligatoire (RG-14) ; conflits médecin ou patient "
					+ "refusés en 409 (RG-01, RG-03) ; médecin désactivé refusé (RG-18).")
	public ResponseEntity<RendezVousResponse> reserver(
			@Valid @RequestBody CreerRendezVousRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(reservationService.reserver(connecte.id(), demande));
	}
}
