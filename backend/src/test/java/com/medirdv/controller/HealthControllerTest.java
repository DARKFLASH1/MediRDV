package com.medirdv.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.HealthDto;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.HealthService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test du contrôleur seul (slice Web MVC) : le service est remplacé par un
 * mock, on ne teste que la route, le format JSON et le code HTTP.
 *
 * La chaîne de sécurité est importée (comme dans AuthControllerTest) : avec
 * Spring Security sur le classpath, le slice en activerait une par défaut qui
 * exigerait un jeton même pour /api/health — or la santé doit rester publique.
 */
@WebMvcTest(HealthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class HealthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private HealthService healthService;

	@Test
	void etatRenvoieOkQuandToutEstJoignable() throws Exception {
		given(healthService.verifier())
				.willReturn(new HealthDto("OK", "OK", Instant.parse("2026-12-26T10:00:00Z")));

		mockMvc.perform(get("/api/health").accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.statut").value("OK"))
				.andExpect(jsonPath("$.base").value("OK"))
				.andExpect(jsonPath("$.horodatage").value("2026-12-26T10:00:00Z"));
	}

	@Test
	void etatRenvoieKoQuandLaBaseEstInjoignable() throws Exception {
		given(healthService.verifier())
				.willReturn(new HealthDto("KO", "KO", Instant.parse("2026-12-26T10:00:00Z")));

		mockMvc.perform(get("/api/health").accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.statut").value("KO"))
				.andExpect(jsonPath("$.base").value("KO"));
	}
}
