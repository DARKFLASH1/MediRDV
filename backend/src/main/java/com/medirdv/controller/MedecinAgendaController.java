package com.medirdv.controller;

import com.medirdv.dto.AgendaMedecinResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.security.UtilisateurConnecte;
import com.medirdv.service.AgendaMedecinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agenda du médecin connecté (M2, sprint S5). La route est réservée au rôle
 * MEDECIN ({@code /api/medecin/**}, RG-12) : l'identifiant du médecin vient
 * toujours du jeton, jamais de l'URL.
 */
@RestController
@RequestMapping("/api/medecin/agenda")
@Tag(name = "Agenda médecin",
		description = "Agenda du médecin connecté, par jour ou par semaine — réservé au rôle "
				+ "MEDECIN (M2, RG-12, RG-13)")
public class MedecinAgendaController {

	private final AgendaMedecinService agendaService;

	public MedecinAgendaController(AgendaMedecinService agendaService) {
		this.agendaService = agendaService;
	}

	@GetMapping
	@Operation(summary = "Consulter mon agenda",
			description = "Rendez-vous actifs (RESERVE, CONFIRME, ARRIVE) du médecin connecté "
					+ "pour un jour ou une semaine (date locale du fuseau de la clinique, RG-13), "
					+ "triés par début. Un rendez-vous annulé n'occupe aucun créneau. Seuls les "
					+ "rendez-vous du médecin du jeton sont renvoyés (RG-12).")
	public AgendaMedecinResponse agenda(
			@Parameter(description = "Date locale AAAA-MM-JJ (défaut : aujourd'hui dans le fuseau "
					+ "de la clinique)")
			@RequestParam(required = false) String date,
			@Parameter(description = "Vue JOUR ou SEMAINE (défaut : SEMAINE)")
			@RequestParam(required = false, defaultValue = "SEMAINE") String vue,
			@AuthenticationPrincipal UtilisateurConnecte connecte) {
		if (connecte == null) {
			throw new EchecAuthentification("Authentification requise");
		}
		return agendaService.agenda(connecte.id(), date, vue);
	}
}
