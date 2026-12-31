package com.medirdv.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.PatientResumeResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.RecherchePatientService;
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
 * Recherche de patient du secrétariat (SE5) : route réservée au rôle
 * SECRETAIRE (RG-12), terme transmis tel quel, refus en 403 pour les autres
 * rôles, 401 sans jeton et 400 pour un terme trop court.
 */
@WebMvcTest(controllers = SecretariatPatientController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class SecretariatPatientControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private RecherchePatientService rechercheService;

	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 5L);
		return jwtService.generer(compte);
	}

	@Test
	void uneSecretaireRechercheUnPatientParSonNom() throws Exception {
		given(rechercheService.rechercher("Martin"))
				.willReturn(List.of(new PatientResumeResponse(8L, "Martin", "Claire",
						"claire@example.fr", "0600000000")));

		mockMvc.perform(get("/api/secretariat/patients").param("recherche", "Martin")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(8))
				.andExpect(jsonPath("$[0].nom").value("Martin"))
				.andExpect(jsonPath("$[0].prenom").value("Claire"))
				.andExpect(jsonPath("$[0].email").value("claire@example.fr"));

		verify(rechercheService).rechercher("Martin");
	}

	@Test
	void sansTermeLeServiceRecoitNull() throws Exception {
		given(rechercheService.rechercher(null)).willReturn(List.of());

		mockMvc.perform(get("/api/secretariat/patients")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isEmpty());

		verify(rechercheService).rechercher(null);
	}

	@Test
	void unTermeTropCourtRenvoie400() throws Exception {
		given(rechercheService.rechercher("a"))
				.willThrow(new ExceptionMetier(null,
						"Saisissez au moins 2 caractères pour rechercher un patient (nom ou email)"));

		mockMvc.perform(get("/api/secretariat/patients").param("recherche", "a")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").doesNotExist())
				.andExpect(jsonPath("$.message")
						.value("Saisissez au moins 2 caractères pour rechercher un patient "
								+ "(nom ou email)"));
	}

	@Test
	void unMedecinNePeutPasRechercherUnPatient() throws Exception {
		mockMvc.perform(get("/api/secretariat/patients").param("recherche", "Martin")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(rechercheService);
	}

	@Test
	void sansJetonLaRechercheEstRefuseeEn401() throws Exception {
		mockMvc.perform(get("/api/secretariat/patients").param("recherche", "Martin"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(rechercheService);
	}

	@Test
	void laReponseNeContientAucuneDonneeDeCompte() throws Exception {
		given(rechercheService.rechercher("Martin"))
				.willReturn(List.of(new PatientResumeResponse(8L, "Martin", "Claire",
						"claire@example.fr", "0600000000")));

		var corps = mockMvc.perform(get("/api/secretariat/patients")
						.param("recherche", "Martin")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		// RG-12 : aucune donnée de compte (mot de passe, rôle, statut).
		assertThat(corps).doesNotContain("motDePasse", "role", "actif");
	}
}
