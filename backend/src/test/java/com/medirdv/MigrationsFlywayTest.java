package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Vérifie que la chaîne Flyway fonctionne sur un vrai PostgreSQL
 * (Testcontainers) : la migration V1 est appliquée au démarrage et aucune
 * migration n'est laissée en attente.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@SpringBootTest
class MigrationsFlywayTest {

	@Autowired
	private Flyway flyway;

	@Test
	void laDerniereMigrationEstAppliquee() {
		var versionCourante = flyway.info().current();

		assertThat(versionCourante).isNotNull();
		// Version la plus récente appliquée : V2 (utilisateur/patient, S2).
		assertThat(versionCourante.getVersion().getVersion()).isEqualTo("2");
	}

	@Test
	void aucuneMigrationEnAttente() {
		// Si une migration est « pending », le démarrage de l'application
		// l'aurait déjà appliquée : sa présence ici indique un dysfonctionnement.
		assertThat(flyway.info().pending()).isEmpty();
	}
}
