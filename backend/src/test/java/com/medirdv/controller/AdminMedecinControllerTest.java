package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerMedecinRequest;
import com.medirdv.dto.MedecinResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.MedecinService;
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
 * Endpoint de création de comptes médecins (A1) : codes HTTP, format de la
 * réponse (mot de passe temporaire affiché une seule fois), refus RG-10 et
 * garde-fous de rôle RG-12 — la chaîne de sécurité complète est importée pour
 * vérifier aussi les 401/403.
 */
@WebMvcTest(controllers = AdminMedecinController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class AdminMedecinControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private MedecinService medecinService;

	private static final String DEMANDE_VALIDE = """
			{
			  "nom": "Martin",
			  "prenom": "Claire",
			  "email": "claire@example.fr",
			  "specialiteId": 7
			}""";

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return jwtService.generer(compte);
	}

	@Test
	void unAdminCreeUnCompteMedecin() throws Exception {
		given(medecinService.creer(any(CreerMedecinRequest.class)))
				.willReturn(new CompteCreeResponse(7L, "claire@example.fr", "Martin", "Claire",
						"MEDECIN", "Cl4ireTemporaire"));

		mockMvc.perform(post("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.role").value("MEDECIN"))
				// RG-19 : le clair n'apparaît qu'ici, une seule fois.
				.andExpect(jsonPath("$.motDePasseTemporaire").value("Cl4ireTemporaire"));
	}

	@Test
	void unAdminListeLesMedecins() throws Exception {
		given(medecinService.lister())
				.willReturn(List.of(new MedecinResponse(7L, "claire@example.fr", "Martin",
						"Claire", "Cardiologie", 30, true)));

		mockMvc.perform(get("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].nom").value("Martin"))
				.andExpect(jsonPath("$[0].specialite").value("Cardiologie"))
				.andExpect(jsonPath("$[0].dureeConsultationMinutes").value(30));
	}

	@Test
	void specialiteAbsenteRenvoie400SansAppelerLeService() throws Exception {
		mockMvc.perform(post("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"nom":"Martin","prenom":"Claire","email":"claire@example.fr"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("specialiteId"));

		// La validation bloque avant la règle métier.
		verifyNoInteractions(medecinService);
	}

	@Test
	void emailDejaUtiliseRenvoie400AvecLaRegleRg10() throws Exception {
		given(medecinService.creer(any(CreerMedecinRequest.class)))
				.willThrow(new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email"));

		mockMvc.perform(post("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-10"));
	}

	@Test
	void specialiteInconnueRenvoie400() throws Exception {
		given(medecinService.creer(any(CreerMedecinRequest.class)))
				.willThrow(new ExceptionMetier(null,
						"Spécialité inconnue : choisissez-en une dans le catalogue"));

		mockMvc.perform(post("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(
						"Spécialité inconnue : choisissez-en une dans le catalogue"));
	}

	@Test
	void requeteSansJetonRenvoie401() throws Exception {
		mockMvc.perform(post("/api/admin/medecins")
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());

		verifyNoInteractions(medecinService);
	}

	@Test
	void unMedecinNePeutPasCreerDeCompte() throws Exception {
		// RG-12 : jeton valide mais rôle insuffisant → 403, pas 401.
		mockMvc.perform(post("/api/admin/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isForbidden());

		verifyNoInteractions(medecinService);
	}
}
