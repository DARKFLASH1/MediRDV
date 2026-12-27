package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.ConnexionRequest;
import com.medirdv.dto.HealthDto;
import com.medirdv.dto.InscriptionRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.controller.HealthController;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.ChangementMotDePasseService;
import com.medirdv.service.ConnexionService;
import com.medirdv.service.HealthService;
import com.medirdv.service.InscriptionService;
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
 * Contrôleurs d'authentification : codes HTTP, format JSON des erreurs et
 * règles de formulaire (RG-20). La chaîne de sécurité complète est importée
 * pour vérifier aussi les réponses 401/403 de SecurityConfig.
 */
@WebMvcTest(controllers = {AuthController.class, HealthController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private InscriptionService inscriptionService;

	@MockitoBean
	private ConnexionService connexionService;

	@MockitoBean
	private HealthService healthService;

	@MockitoBean
	private ChangementMotDePasseService changementMotDePasse;

	private static final String INSCRIPTION_VALIDE = """
			{
			  "nom": "Dupont",
			  "prenom": "Marie",
			  "telephone": "06 12 34 56 78",
			  "email": "marie@example.fr",
			  "motDePasse": "motdepasse123"
			}""";

	@Test
	void inscriptionValideRenvoie201EtLeJeton() throws Exception {
		given(inscriptionService.inscrire(any(InscriptionRequest.class)))
				.willReturn(TokenResponse.bearer("jeton-signé", 1800L, "PATIENT", "Dupont",
						"Marie", false));

		mockMvc.perform(post("/api/auth/inscription")
						.contentType(MediaType.APPLICATION_JSON)
						.content(INSCRIPTION_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.token").value("jeton-signé"))
				.andExpect(jsonPath("$.type").value("Bearer"))
				.andExpect(jsonPath("$.role").value("PATIENT"));
	}

	@Test
	void motDePasseTropCourtEstRefuseAvecLaRegleRg20() throws Exception {
		// RG-20 : la contrainte porte sur le DTO, indépendamment du service
		// (jamais appelé ici — la validation bloque avant).
		String demande = INSCRIPTION_VALIDE.replace("motdepasse123", "court");

		mockMvc.perform(post("/api/auth/inscription")
						.contentType(MediaType.APPLICATION_JSON)
						.content(demande))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("motDePasse"))
				.andExpect(jsonPath("$.champs[0].message")
						.value("Le mot de passe doit contenir au moins 8 caractères (RG-20)"));
	}

	@Test
	void emailInvalideEstRefuse() throws Exception {
		String demande = INSCRIPTION_VALIDE.replace("marie@example.fr", "pas-un-email");

		mockMvc.perform(post("/api/auth/inscription")
						.contentType(MediaType.APPLICATION_JSON)
						.content(demande))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[?(@.champ == 'email')]").exists());
	}

	@Test
	void emailDejaUtiliseRenvoie400AvecLeCodeRg10() throws Exception {
		given(inscriptionService.inscrire(any(InscriptionRequest.class)))
				.willThrow(new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email"));

		mockMvc.perform(post("/api/auth/inscription")
						.contentType(MediaType.APPLICATION_JSON)
						.content(INSCRIPTION_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-10"))
				.andExpect(jsonPath("$.message").value("Un compte existe déjà avec cet email"));
	}

	@Test
	void mauvaisIdentifiantsRenvoie401SansDetail() throws Exception {
		given(connexionService.connecter(any(ConnexionRequest.class)))
				.willThrow(new EchecAuthentification("Email ou mot de passe incorrect"));

		mockMvc.perform(post("/api/auth/connexion")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "marie@example.fr", "motDePasse": "faux"}"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Email ou mot de passe incorrect"))
				// Aucun détail : ni le champ fautif, ni la référence d'une règle.
				.andExpect(jsonPath("$.code").isEmpty())
				.andExpect(jsonPath("$.champs").isEmpty());
	}

	@Test
	void compteDesactiveRenvoie401AvecLeCodeRg17() throws Exception {
		given(connexionService.connecter(any(ConnexionRequest.class)))
				.willThrow(new EchecAuthentification("Votre compte a été désactivé", "RG-17"));

		mockMvc.perform(post("/api/auth/connexion")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email": "marie@example.fr", "motDePasse": "bon"}"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("RG-17"));
	}

	@Test
	void requeteSansJetonSurRouteProtegeeRenvoie401() throws Exception {
		// /api/admin/** exige le rôle ADMIN (RG-12) : sans jeton, la chaîne
		// de sécurité répond avant même que le contrôleur soit atteint.
		mockMvc.perform(get("/api/admin/secretaires"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());
	}

	@Test
	void changementDeMotDePasseSansJetonRenvoie401() throws Exception {
		// La route est dans la liste « hors verrou » (un compte verrouillé doit
		// pouvoir l'appeler) : sans jeton, c'est le contrôleur qui refuse.
		mockMvc.perform(put("/api/auth/mot-de-passe")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"motDePasseActuel":"Ancien1234","nouveauMotDePasse":"Nouveau1234"}"""))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());

		verifyNoInteractions(changementMotDePasse);
	}

	@Test
	void laSanteRestePublique() throws Exception {
		// Garde-fou de non-régression : /api/health doit rester accessible
		// sans jeton (S1), sinon l'alerte de monitoring ne marche plus.
		given(healthService.verifier())
				.willReturn(new HealthDto("OK", "OK", Instant.parse("2026-12-26T10:00:00Z")));

		mockMvc.perform(get("/api/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.statut").value("OK"));
	}
}
