package com.medirdv.controller;

import com.medirdv.dto.CreneauxMedecinResponse;
import com.medirdv.dto.MedecinResumeResponse;
import com.medirdv.service.ProfilMedecinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Catalogue et créneaux libres des médecins (P3, sprint S3 ; recherche P2,
 * sprint S4), destinés au patient qui veut choisir un horaire.
 *
 * Aucune règle de rôle particulière : la chaîne de sécurité exige déjà une
 * authentification sur toutes les routes non listées (RG-12) — le serveur
 * s'en charge, la route Angular côté client n'est qu'un confort. L'identifiant
 * du médecin ne vient que de l'URL, en lecture seule : il n'y a rien à
 * protéger au-delà de l'authentification.
 */
@RestController
@RequestMapping("/api/medecins")
@Tag(name = "Médecins (catalogue)",
		description = "Catalogue des médecins et de leurs créneaux libres — tout compte "
				+ "connecté (P3, RG-05, RG-13)")
public class MedecinController {

	private final ProfilMedecinService profilMedecinService;

	public MedecinController(ProfilMedecinService profilMedecinService) {
		this.profilMedecinService = profilMedecinService;
	}

	@GetMapping
	@Operation(summary = "Lister ou rechercher les médecins",
			description = "Nom, prénom et spécialité — pour ouvrir un profil. Filtre optionnel "
					+ "par spécialité exacte et par partie du nom (sans casse ni accents). "
					+ "Seuls les médecins actifs figurent (RG-17) ; les données du compte "
					+ "(email) ne sont jamais renvoyées (RG-12).")
	public List<MedecinResumeResponse> lister(
			@Parameter(description = "Nom exact de la spécialité, ex. Cardiologie")
			@RequestParam(required = false) String specialite,
			@Parameter(description = "Partie du nom ou du prénom, sans casse ni accents")
			@RequestParam(required = false) String nom) {
		return profilMedecinService.listerMedecins(specialite, nom);
	}

	@GetMapping("/{id}/creneaux")
	@Operation(summary = "Créneaux libres d'un médecin",
			description = "Créneaux calculés à partir des disponibilités et de la durée de "
					+ "consultation (RG-05), regroupés par jour local (RG-13), horizon "
					+ "borné. Seuls les créneaux à venir et non occupés par un "
					+ "rendez-vous actif apparaissent.")
	public CreneauxMedecinResponse creneaux(@PathVariable Long id) {
		return profilMedecinService.creneaux(id);
	}
}
