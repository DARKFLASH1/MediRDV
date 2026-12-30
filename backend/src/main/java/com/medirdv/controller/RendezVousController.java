package com.medirdv.controller;

import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.ReporterRendezVousRequest;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Rendez-vous du patient (P4, P5, P6, sprint S4). Toute la classe exige le
 * rôle PATIENT (RG-12, {@code SecurityConfig}) : l'identité du patient vient
 * toujours du jeton, jamais du corps de la requête.
 */
@RestController
@RequestMapping("/api/rendez-vous")
@Tag(name = "Rendez-vous",
		description = "Réservation, annulation et report des rendez-vous par le patient "
				+ "(P4, P5, P6, RG-01, RG-02, RG-03, RG-04, RG-06, RG-14, RG-15, RG-16)")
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

	@DeleteMapping("/{id}")
	@Operation(summary = "Annuler un rendez-vous",
			description = "Annule un rendez-vous du patient connecté : statut ANNULE, créneau "
					+ "libéré (RG-05) et annulation historisée (RG-16). Refusé si le rendez-vous "
					+ "n'est pas RESERVE ou CONFIRME (RG-04), s'il commence dans moins de 2 h "
					+ "(RG-02) ou s'il appartient à un autre patient (404, RG-12).")
	public RendezVousResponse annuler(
			@Parameter(description = "Identifiant du rendez-vous à annuler")
			@PathVariable Long id,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		return reservationService.annuler(connecte.id(), id);
	}

	@PostMapping("/{id}/report")
	@Operation(summary = "Reporter un rendez-vous sur un nouveau créneau",
			description = "Annule l'ancien rendez-vous et en crée un nouveau au statut RESERVE "
					+ "avec le même motif, dans une seule transaction (RG-06). L'ancien doit être "
					+ "RESERVE ou CONFIRME et commencer dans au moins 2 h (RG-02) ; le nouveau "
					+ "créneau est validé comme une réservation (RG-15, RG-01, RG-03, RG-18). "
					+ "En cas de refus, l'ancien reste inchangé. Historique des deux opérations "
					+ "(RG-16).")
	public ResponseEntity<RendezVousResponse> reporter(
			@Parameter(description = "Identifiant du rendez-vous à reporter")
			@PathVariable Long id,
			@Valid @RequestBody ReporterRendezVousRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(reservationService.reporter(connecte.id(), id, demande));
	}
}
