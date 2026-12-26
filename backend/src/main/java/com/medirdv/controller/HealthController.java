package com.medirdv.controller;

import com.medirdv.dto.HealthDto;
import com.medirdv.service.HealthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Point d'entrée {@code GET /api/health} : état de l'application et de la base.
 * Première route de l'API, écrite pour le squelette fonctionnel (issue #4).
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

	private final HealthService healthService;

	public HealthController(HealthService healthService) {
		this.healthService = healthService;
	}

	/** Renvoie l'état courant au format JSON. */
	@GetMapping
	public HealthDto etat() {
		return healthService.verifier();
	}
}
