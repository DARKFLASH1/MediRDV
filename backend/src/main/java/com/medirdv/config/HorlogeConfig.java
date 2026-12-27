package com.medirdv.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Horloge injectable : les calculs qui dépendent du temps (créneaux libres
 * RG-05, plus tard les limites d'annulation RG-02) lisent l'heure à travers
 * ce bean. Les tests la remplacent par {@code Clock.fixed(...)} — aucun
 * calcul de créneau n'attend le temps réel.
 */
@Configuration
public class HorlogeConfig {

	@Bean
	Clock horloge() {
		return Clock.systemUTC();
	}
}
