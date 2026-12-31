package com.medirdv.controller;

import com.medirdv.dto.PatientResumeResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.RecherchePatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Recherche de patient pour le secrétariat (SE5, sprint S5). La route est
 * réservée au rôle SECRETAIRE ({@code /api/secretariat/**}, RG-12) : la
 * secrétaire retrouve l'appelant par son nom ou son email avant de réserver
 * pour lui.
 */
@RestController
@RequestMapping("/api/secretariat/patients")
@Tag(name = "Secrétariat",
		description = "Recherche de patient pour réserver à sa place — réservé au rôle "
				+ "SECRETAIRE (SE5, RG-10, RG-12)")
public class SecretariatPatientController {

	private final RecherchePatientService rechercheService;

	public SecretariatPatientController(RecherchePatientService rechercheService) {
		this.rechercheService = rechercheService;
	}

	@GetMapping
	@Operation(summary = "Rechercher un patient",
			description = "Liste les patients dont le nom, le prénom ou l'email contient le "
					+ "terme saisi, sans tenir compte de la casse (SE5) — 20 résultats max. "
					+ "Un patient sans compte n'apparaît pas : il doit d'abord créer son "
					+ "compte. Refusé en 400 si le terme fait moins de 2 caractères. "
					+ "Réponse limitée aux données de contact (RG-12).")
	public List<PatientResumeResponse> rechercher(
			@Parameter(description = "Nom, prénom ou email (2 caractères minimum)")
			@RequestParam(required = false) String recherche,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return rechercheService.rechercher(recherche);
	}
}
