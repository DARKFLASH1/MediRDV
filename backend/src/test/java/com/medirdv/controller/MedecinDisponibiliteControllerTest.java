package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.DisponibiliteRequest;
import com.medirdv.dto.DisponibiliteResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.DisponibiliteService;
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
 * Endpoints des disponibilités (M1) : codes HTTP (201/200/204/400/404),
 * validation du formulaire, refus RG-08 et garde-fous RG-12 — l'identifiant
 * passé au service est celui du jeton, jamais celui de l'URL.
 */
@WebMvcTest(controllers = MedecinDisponibiliteController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class MedecinDisponibiliteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private DisponibiliteService disponibiliteService;

	private static final String DEMANDE_VALIDE = """
			{"jourSemaine": 1, "heureDebut": "09:00", "heureFin": "10:00"}""";

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return jwtService.generer(compte);
	}

	@Test
	void unMedecinListeSesDisponibilites() throws Exception {
		// Le service est appelé avec l'id du jeton (1L), pas avec un id d'URL.
		given(disponibiliteService.lister(1L))
				.willReturn(List.of(new DisponibiliteResponse(10L, 1, "09:00", "10:00")));

		mockMvc.perform(get("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].heureDebut").value("09:00"))
				.andExpect(jsonPath("$[0].jourSemaine").value(1));
	}

	@Test
	void unMedecinAjouteUnePlage() throws Exception {
		given(disponibiliteService.ajouter(eq(1L), any(DisponibiliteRequest.class)))
				.willReturn(new DisponibiliteResponse(10L, 3, "14:00", "17:00"));

		mockMvc.perform(post("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(10))
				.andExpect(jsonPath("$.heureFin").value("17:00"));
	}

	@Test
	void unMedecinModifieUnePlage() throws Exception {
		given(disponibiliteService.modifier(eq(1L), eq(10L), any(DisponibiliteRequest.class)))
				.willReturn(new DisponibiliteResponse(10L, 1, "09:00", "12:00"));

		mockMvc.perform(put("/api/medecin/disponibilites/10")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.heureFin").value("12:00"));
	}

	@Test
	void unMedecinSupprimeUnePlage() throws Exception {
		mockMvc.perform(delete("/api/medecin/disponibilites/10")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isNoContent());
	}

	@Test
	void heureMalFormateeRenvoie400SansAppelerLeService() throws Exception {
		mockMvc.perform(post("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jourSemaine": 1, "heureDebut": "9h", "heureFin": "10:00"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("heureDebut"));

		// La validation de format bloque avant la règle métier.
		verifyNoInteractions(disponibiliteService);
	}

	@Test
	void jourHorsBornesRenvoie400() throws Exception {
		mockMvc.perform(post("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"jourSemaine": 8, "heureDebut": "09:00", "heureFin": "10:00"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("jourSemaine"));

		verifyNoInteractions(disponibiliteService);
	}

	@Test
	void chevauchementRenvoie400AvecLeCodeRg08() throws Exception {
		given(disponibiliteService.ajouter(anyLong(), any(DisponibiliteRequest.class)))
				.willThrow(new ExceptionMetier("RG-08",
						"Cette plage chevauche une plage déjà définie le même jour"));

		mockMvc.perform(post("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-08"))
				.andExpect(jsonPath("$.message").value(
						"Cette plage chevauche une plage déjà définie le même jour"));
	}

	@Test
	void plageDunAutreMedecinRenvoie404() throws Exception {
		// RG-12 : pour un médecin qui n'en est pas le propriétaire, la plage
		// n'existe pas — jamais d'indice sur les autres agendas.
		doThrow(new RessourceIntrouvable("Disponibilité introuvable"))
				.when(disponibiliteService).supprimer(eq(1L), eq(99L));

		mockMvc.perform(delete("/api/medecin/disponibilites/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Disponibilité introuvable"));
	}

	@Test
	void requeteSansJetonRenvoie401() throws Exception {
		mockMvc.perform(get("/api/medecin/disponibilites"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());

		verifyNoInteractions(disponibiliteService);
	}

	@Test
	void unPatientNePeutPasGererLesDisponibilites() throws Exception {
		// RG-12 : jeton valide mais rôle insuffisant → 403, pas 401.
		mockMvc.perform(post("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isForbidden());

		verifyNoInteractions(disponibiliteService);
	}

	@Test
	void unAdminNePeutPasGererLesDisponibilites() throws Exception {
		// RG-12 : l'admin n'est pas médecin non plus.
		mockMvc.perform(get("/api/medecin/disponibilites")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(disponibiliteService);
	}
}
