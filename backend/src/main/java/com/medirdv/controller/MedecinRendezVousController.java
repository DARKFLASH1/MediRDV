package com.medirdv.controller;

import com.medirdv.dto.RendezVousResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.ClotureConsultationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Actions du médecin sur ses rendez-vous (M3, sprint S5). La route est
 * réservée au rôle MEDECIN ({@code /api/medecin/**}, RG-12) : l'identifiant du
 * médecin vient toujours du jeton, jamais de l'URL.
 */
@RestController
@RequestMapping("/api/medecin/rendez-vous")
@Tag(name = "Rendez-vous médecin",
		description = "Clôture d'une consultation par le médecin connecté — réservé au rôle "
				+ "MEDECIN (M3, RG-04, RG-12, RG-16)")
public class MedecinRendezVousController {

	private final ClotureConsultationService clotureService;

	public MedecinRendezVousController(ClotureConsultationService clotureService) {
		this.clotureService = clotureService;
	}

	@PostMapping("/{id}/terminer")
	@Operation(summary = "Clôturer une consultation",
			description = "Passe un rendez-vous du médecin connecté de ARRIVE à TERMINE et "
					+ "historise le changement (RG-04, RG-16). Refusé si le rendez-vous n'est "
					+ "pas ARRIVE (RG-04) ou s'il appartient à un autre médecin (404, RG-12).")
	public RendezVousResponse terminer(
			@Parameter(description = "Identifiant du rendez-vous à clôturer")
			@PathVariable Long id,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return clotureService.terminer(connecte.id(), id);
	}
}
