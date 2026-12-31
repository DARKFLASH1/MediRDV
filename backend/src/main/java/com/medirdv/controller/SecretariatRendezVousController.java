package com.medirdv.controller;

import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.TableauJourResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.MarquageArriveeService;
import com.medirdv.service.TableauJourService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Actions du secrétariat sur les rendez-vous (SE1 et SE2, sprint S5). La
 * route est réservée au rôle SECRETAIRE ({@code /api/secretariat/**}, RG-12) :
 * le secrétariat voit et fait évoluer les rendez-vous de tous les médecins,
 * mais rien d'autre.
 */
@RestController
@RequestMapping("/api/secretariat/rendez-vous")
@Tag(name = "Secrétariat",
		description = "Tableau du jour et marquage des arrivées — réservé au rôle "
				+ "SECRETAIRE (SE1, SE2, RG-04, RG-07, RG-12, RG-16)")
public class SecretariatRendezVousController {

	private final TableauJourService tableauService;

	private final MarquageArriveeService arriveeService;

	public SecretariatRendezVousController(TableauJourService tableauService,
			MarquageArriveeService arriveeService) {
		this.tableauService = tableauService;
		this.arriveeService = arriveeService;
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
		return arriveeService.marquerArrive(connecte.id(), id);
	}
}
