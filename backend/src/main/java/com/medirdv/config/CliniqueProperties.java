package com.medirdv.config;

import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Fuseau horaire de la clinique (RG-13) : les disponibilités sont des heures
 * locales (« lundi 9h-12h ») et les créneaux en découlent, tandis que les
 * instants sont stockés en UTC. Ce fuseau sert à convertir les deux sens.
 */
@ConfigurationProperties(prefix = "medirdv.clinique")
public record CliniqueProperties(String fuseau) {

	/**
	 * Zone IANA ({@code Europe/Paris}). La conversion est faite ici pour que
	 * un fuseau invalide fasse échouer le démarrage, pas une requête.
	 */
	public ZoneId zone() {
		return ZoneId.of(fuseau);
	}
}
