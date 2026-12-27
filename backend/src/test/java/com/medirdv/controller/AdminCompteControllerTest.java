package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.CompteAdminService;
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
 * Endpoint d'administration (A2) : codes HTTP, format de la réponse (mot de
 * passe temporaire affiché une seule fois), refus RG-10 et surtout les garde-fous
 * de rôle RG-12 — la chaîne de sécurité complète est importée pour vérifier
 * aussi les 401/403.
 */
@WebMvcTest(controllers = AdminCompteController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class AdminCompteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private CompteAdminService compteAdminService;

	private static final String DEMANDE_VALIDE = """
			{
			  "nom": "Martin",
			  "prenom": "Claire",
			  "email": "claire@example.fr"
			}""";

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return jwtService.generer(compte);
	}

	@Test
	void unAdminCreeUnSecretaireEtRecupereLeMotDePasseUneSeuleFois() throws Exception {
		given(compteAdminService.creerSecretaire(any(CreerSecretaireRequest.class)))
				.willReturn(new CompteCreeResponse(7L, "claire@example.fr", "Martin",
						"Claire", "SECRETAIRE", "aB3xY7kQ2mNz"));

		mockMvc.perform(post("/api/admin/secretaires")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.role").value("SECRETAIRE"))
				.andExpect(jsonPath("$.motDePasseTemporaire").value("aB3xY7kQ2mNz"))
				.andExpect(jsonPath("$.email").value("claire@example.fr"));
	}

	@Test
	void requeteSansJetonRenvoie401() throws Exception {
		mockMvc.perform(post("/api/admin/secretaires")
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void unPatientNePeutPasCreerDeSecretaire() throws Exception {
		// RG-12 : jeton valide mais rôle insuffisant → 403, pas 401 : le jeton
		// a été accepté, c'est l'autorisation qui refuse.
		mockMvc.perform(post("/api/admin/secretaires")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.message").value(
						"Accès refusé : votre rôle ne permet pas cette action"));
	}

	@Test
	void emailDejaUtiliseRenvoie400AvecLeCodeRg10() throws Exception {
		given(compteAdminService.creerSecretaire(any(CreerSecretaireRequest.class)))
				.willThrow(new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email"));

		mockMvc.perform(post("/api/admin/secretaires")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-10"));
	}

	@Test
	void formulaireInvalideRenvoie400SansAppelerLeService() throws Exception {
		String invalide = DEMANDE_VALIDE.replace("claire@example.fr", "pas-un-email");

		mockMvc.perform(post("/api/admin/secretaires")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(invalide))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("email"));

		// La validation bloque avant toute règle métier.
		verifyNoInteractions(compteAdminService);
	}
}
