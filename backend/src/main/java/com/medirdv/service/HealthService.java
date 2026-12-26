package com.medirdv.service;

import com.medirdv.dto.HealthDto;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;

/**
 * Vérifie que la base de données est joignable depuis l'application.
 *
 * C'est le cœur du squelette fonctionnel (S1) : l'endpoint {@code /api/health}
 * prouve que le front, l'API et la base communiquent. Aucune règle métier ici,
 * aucune dépendance à Spring : le service est testable unitairement.
 */
@Service
public class HealthService {

	/** Délai maximum, en secondes, accordé à la base pour valider la connexion. */
	private static final int DELAI_VALIDATION_SECONDES = 2;

	private final DataSource dataSource;

	public HealthService(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	/**
	 * Interroge la base et renvoie l'état combiné de l'application et de la base.
	 * Une base injoignable donne un statut « KO » : l'application répond, mais
	 * elle est inutilisable sans base.
	 */
	public HealthDto verifier() {
		boolean baseJoignable = baseJoignable();
		return new HealthDto(baseJoignable ? "OK" : "KO", baseJoignable ? "OK" : "KO", Instant.now());
	}

	private boolean baseJoignable() {
		try (Connection connexion = dataSource.getConnection()) {
			return connexion.isValid(DELAI_VALIDATION_SECONDES);
		} catch (SQLException e) {
			// Une erreur de connexion est un résultat métier ici : la base est KO.
			return false;
		}
	}
}
