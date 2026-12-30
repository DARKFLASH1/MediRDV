package com.medirdv.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.AgendaMedecinResponse;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.AgendaMedecinService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Endpoint de l'agenda médecin (M2) : l'identifiant vient du jeton (RG-12),
 * les rôles non-médecins sont refusés en 403 et les paramètres invalides en 400.
 */
@WebMvcTest(controllers = MedecinAgendaController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class MedecinAgendaControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private AgendaMedecinService agendaService;

	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 5L);
		return jwtService.generer(compte);
	}

	private static RendezVousResponse reponse() {
		return new RendezVousResponse(99L, 5L, "Benali", "Karim", "Cardiologie", 8L,
				"Martin", "Claire", "0600000000", "2027-01-06T08:00:00Z",
				"2027-01-06T08:30:00Z", "ARRIVE", "Contrôle");
	}

	@Test
	void unMedecinConsulteSonAgendaAvecLesParametresEtLIdentiteDuJeton() throws Exception {
		given(agendaService.agenda(5L, "2027-01-06", "JOUR")).willReturn(
				new AgendaMedecinResponse("Europe/Paris", "2027-01-06", "2027-01-06", "JOUR",
						List.of(reponse())));

		mockMvc.perform(get("/api/medecin/agenda")
						.param("date", "2027-01-06")
						.param("vue", "JOUR")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fuseau").value("Europe/Paris"))
				.andExpect(jsonPath("$.dateDebut").value("2027-01-06"))
				.andExpect(jsonPath("$.vue").value("JOUR"))
				.andExpect(jsonPath("$.rendezVous[0].id").value(99))
				.andExpect(jsonPath("$.rendezVous[0].telephonePatient").value("0600000000"))
				.andExpect(jsonPath("$.rendezVous[0].statut").value("ARRIVE"));
	}

	@Test
	void sansParametreLaVueSemaineEstDemandeeParDefaut() throws Exception {
		given(agendaService.agenda(5L, null, "SEMAINE")).willReturn(
				new AgendaMedecinResponse("Europe/Paris", "2027-01-04", "2027-01-10",
						"SEMAINE", List.of()));

		mockMvc.perform(get("/api/medecin/agenda")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.vue").value("SEMAINE"));
	}

	@Test
	void uneDateInvalideRenvoie400AvecLeMessageMetier() throws Exception {
		given(agendaService.agenda(5L, "demain", "JOUR"))
				.willThrow(new ExceptionMetier(null, "Date invalide : utilisez le format AAAA-MM-JJ"));

		mockMvc.perform(get("/api/medecin/agenda")
						.param("date", "demain")
						.param("vue", "JOUR")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(
						"Date invalide : utilisez le format AAAA-MM-JJ"));
	}

	@Test
	void unPatientNePeutPasAccederALAgendaMedecin() throws Exception {
		mockMvc.perform(get("/api/medecin/agenda")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(agendaService);
	}

	@Test
	void unSecretaireNePeutPasAccederALAgendaMedecin() throws Exception {
		mockMvc.perform(get("/api/medecin/agenda")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(agendaService);
	}

	@Test
	void sansJetonLAgendaEstRefuseEn401() throws Exception {
		mockMvc.perform(get("/api/medecin/agenda"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(agendaService);
	}
}
