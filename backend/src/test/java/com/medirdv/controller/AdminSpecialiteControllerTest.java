package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.SpecialiteRequest;
import com.medirdv.dto.SpecialiteResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.SpecialiteService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Endpoints de gestion des spécialités (A3) : codes HTTP (201/200/204/400/404),
 * format des réponses et garde-fous RG-12 — la chaîne de sécurité complète est
 * importée pour vérifier aussi les 401/403.
 */
@WebMvcTest(controllers = AdminSpecialiteController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class AdminSpecialiteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private SpecialiteService specialiteService;

	private static final String DEMANDE_VALIDE = "{\"nom\": \"Cardiologie\"}";

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return jwtService.generer(compte);
	}

	@Test
	void unAdminListeLesSpecialites() throws Exception {
		given(specialiteService.lister())
				.willReturn(List.of(new SpecialiteResponse(1L, "Cardiologie"),
						new SpecialiteResponse(2L, "Dermatologie")));

		mockMvc.perform(get("/api/admin/specialites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].nom").value("Cardiologie"));
	}

	@Test
	void unAdminCreeUneSpecialite() throws Exception {
		given(specialiteService.creer(any(SpecialiteRequest.class)))
				.willReturn(new SpecialiteResponse(7L, "Cardiologie"));

		mockMvc.perform(post("/api/admin/specialites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.nom").value("Cardiologie"));
	}

	@Test
	void unAdminRenommeUneSpecialite() throws Exception {
		given(specialiteService.renommer(anyLong(), any(SpecialiteRequest.class)))
				.willReturn(new SpecialiteResponse(1L, "Cardiologie pédiatrique"));

		mockMvc.perform(put("/api/admin/specialites/1")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nom\": \"Cardiologie pédiatrique\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nom").value("Cardiologie pédiatrique"));
	}

	@Test
	void unAdminSupprimeUneSpecialiteLibre() throws Exception {
		mockMvc.perform(delete("/api/admin/specialites/1")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isNoContent());
	}

	@Test
	void suppressionRefuseeQuandUnMedecinEstRattache() throws Exception {
		// supprimer() est void : doThrow plutôt que given()/willThrow().
		doThrow(new ExceptionMetier("RG-11",
				"Cette spécialité est rattachée à 2 médecin(s) : suppression impossible"))
				.when(specialiteService).supprimer(anyLong());

		mockMvc.perform(delete("/api/admin/specialites/1")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-11"))
				.andExpect(jsonPath("$.message").value(
						"Cette spécialité est rattachée à 2 médecin(s) : suppression impossible"));
	}

	@Test
	void nomDejaUtiliseRenvoie400AvecLeCodeRg11() throws Exception {
		given(specialiteService.creer(any(SpecialiteRequest.class)))
				.willThrow(new ExceptionMetier("RG-11", "Une spécialité existe déjà avec ce nom"));

		mockMvc.perform(post("/api/admin/specialites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-11"));
	}

	@Test
	void identifiantInconnuRenvoie404() throws Exception {
		doThrow(new RessourceIntrouvable("Spécialité introuvable"))
				.when(specialiteService).supprimer(anyLong());

		mockMvc.perform(delete("/api/admin/specialites/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Spécialité introuvable"));
	}

	@Test
	void requeteSansJetonRenvoie401() throws Exception {
		mockMvc.perform(post("/api/admin/specialites")
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void unPatientNePeutPasGererLesSpecialites() throws Exception {
		// RG-12 : jeton valide mais rôle insuffisant → 403, pas 401.
		mockMvc.perform(delete("/api/admin/specialites/1")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(specialiteService);
	}

	@Test
	void nomVideRenvoie400SansAppelerLeService() throws Exception {
		mockMvc.perform(post("/api/admin/specialites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nom\": \"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("nom"));

		// La validation bloque avant toute règle métier.
		verifyNoInteractions(specialiteService);
	}
}
