package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.medirdv.dto.HealthDto;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

/**
 * Tests unitaires du service de santé : la base est simulée (mock), aucune
 * base réelle n'est nécessaire.
 */
class HealthServiceTest {

	@Test
	void baseJoignableDonneUnStatutOk() throws SQLException {
		DataSource dataSource = mock(DataSource.class);
		Connection connexion = mock(Connection.class);
		when(dataSource.getConnection()).thenReturn(connexion);
		when(connexion.isValid(2)).thenReturn(true);

		HealthDto etat = new HealthService(dataSource).verifier();

		assertThat(etat.statut()).isEqualTo("OK");
		assertThat(etat.base()).isEqualTo("OK");
		assertThat(etat.horodatage()).isNotNull();
	}

	@Test
	void baseInjoignableDonneUnStatutKo() throws SQLException {
		DataSource dataSource = mock(DataSource.class);
		when(dataSource.getConnection()).thenThrow(new SQLException("connexion refusée"));

		HealthDto etat = new HealthService(dataSource).verifier();

		assertThat(etat.statut()).isEqualTo("KO");
		assertThat(etat.base()).isEqualTo("KO");
	}
}
