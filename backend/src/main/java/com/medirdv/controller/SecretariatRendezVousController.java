package com.medirdv.controller;

import com.medirdv.dto.ChangerStatutRequest;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.ReserverPourPatientRequest;
import com.medirdv.dto.TableauJourResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.MarquageStatutService;
import com.medirdv.service.ReservationService;
import com.medirdv.service.TableauJourService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Actions du secrétariat sur les rendez-vous (SE1 à SE5, sprint S5).
 * La route est réservée au rôle SECRETAIRE ({@code /api/secretariat/**},
 * RG-12) : le secrétariat voit et fait évoluer les rendez-vous de tous les
 * médecins, mais rien d'autre.
 */
@RestController
@RequestMapping("/api/secretariat/rendez-vous")
@Tag(name = "Secrétariat",
		description = "Tableau du jour, réservation pour un patient, arrivées, absences et "
				+ "changements de statut — réservé au rôle SECRETAIRE (SE1 à SE5, RG-02, "
				+ "RG-04, RG-07, RG-12, RG-14 à RG-16)")
public class SecretariatRendezVousController {

	private final TableauJourService tableauService;

	private final MarquageStatutService statutService;

	private final ReservationService reservationService;

	public SecretariatRendezVousController(TableauJourService tableauService,
			MarquageStatutService statutService, ReservationService reservationService) {
		this.tableauService = tableauService;
		this.statutService = statutService;
		this.reservationService = reservationService;
	}

	@GetMapping
	@Operation(summary = "Voir les rendez-vous du jour",
			description = "Rendez-vous de la journée pour tous les médecins, tous statuts "
					+ "confondus, triés par heure (SE1). Date locale du fuseau de la "
					+ "clinique (RG-13), filtres optionnels par médecin et par statut. "
					+ "Réservé au secrétariat (RG-12).")
	public TableauJourResponse tableau(
			@Parameter(description = "Date locale AAAA-MM-JJ (défaut : aujourd'hui dans le "
					+ "fuseau de la clinique)")
			@RequestParam(required = false) String date,
			@Parameter(description = "Filtre : identifiant d'un médecin (défaut : tous)")
			@RequestParam(required = false) Long medecinId,
			@Parameter(description = "Filtre : statut exact, ex. CONFIRME (défaut : tous)")
			@RequestParam(required = false) String statut,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return tableauService.tableau(date, medecinId, statut);
	}

	@PostMapping("/{id}/arrivee")
	@Operation(summary = "Marquer un patient comme arrivé",
			description = "Passe un rendez-vous RESERVE ou CONFIRME à ARRIVE (SE2, RG-04), "
					+ "uniquement le jour du rendez-vous dans le fuseau de la clinique "
					+ "(RG-07), et historise le changement avec le secrétaire comme auteur "
					+ "(RG-16). Refusé en 400 pour un autre statut ou un autre jour, en 404 "
					+ "si le rendez-vous n'existe pas.")
	public RendezVousResponse marquerArrive(
			@Parameter(description = "Identifiant du rendez-vous à marquer arrivé")
			@PathVariable Long id,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return statutService.marquerArrive(connecte.id(), id);
	}

	@PostMapping("/{id}/absence")
	@Operation(summary = "Marquer un patient comme absent",
			description = "Passe un rendez-vous RESERVE ou CONFIRME à ABSENT (SE3, RG-04), "
					+ "uniquement le jour du rendez-vous et après son heure de début dans le "
					+ "fuseau de la clinique (RG-07), et historise le changement avec le "
					+ "secrétaire comme auteur (RG-16). Refusé en 400 pour un autre statut, "
					+ "un autre jour ou une heure de début pas encore atteinte, en 404 si le "
					+ "rendez-vous n'existe pas.")
	public RendezVousResponse marquerAbsent(
			@Parameter(description = "Identifiant du rendez-vous à marquer absent")
			@PathVariable Long id,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return statutService.marquerAbsent(connecte.id(), id);
	}

	@PostMapping("/{id}/statut")
	@Operation(summary = "Changer le statut d'un rendez-vous",
			description = "Confirme, clôture ou annule un rendez-vous (SE4) : CONFIRME depuis "
					+ "RESERVE, TERMINE depuis ARRIVE, ANNULE depuis RESERVE ou CONFIRME "
					+ "(RG-04) — y compris à moins de 2 h du début, la secrétaire n'étant pas "
					+ "soumise à RG-02 — et historise le changement avec le secrétaire comme "
					+ "auteur (RG-16). ARRIVE et ABSENT passent par leur action dédiée "
					+ "(RG-07). Refusé en 400 pour une transition interdite ou un statut "
					+ "invalide, en 404 si le rendez-vous n'existe pas.")
	public RendezVousResponse changerStatut(
			@Parameter(description = "Identifiant du rendez-vous à faire évoluer")
			@PathVariable Long id,
			@Valid @RequestBody ChangerStatutRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return statutService.changerStatut(connecte.id(), id, demande.statut());
	}

	@PostMapping
	@Operation(summary = "Réserver un rendez-vous pour un patient",
			description = "Crée un rendez-vous RESERVE au nom d'un patient choisi (SE5) : "
					+ "même validation que la réservation par le patient (RG-14 motif, "
					+ "RG-15 créneau, RG-01 / RG-03 chevauchements, RG-18 médecin actif) et "
					+ "historisation avec la secrétaire comme auteur (RG-16). Le patient doit "
					+ "exister en base : un patient sans compte n'est pas trouvable. Refusé "
					+ "en 400 pour un champ manquant, en 404 patient ou médecin introuvable, "
					+ "en 409 pour un créneau pris.")
	public ResponseEntity<RendezVousResponse> reserverPourPatient(
			@Valid @RequestBody ReserverPourPatientRequest demande,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(reservationService.reserverPourPatient(connecte.id(), demande));
	}
}
