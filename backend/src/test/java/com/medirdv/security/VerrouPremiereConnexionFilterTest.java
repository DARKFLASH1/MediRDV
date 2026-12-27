package com.medirdv.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.medirdv.config.LockProperties;
import com.medirdv.entity.RoleUtilisateur;
import jakarta.servlet.FilterChain;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

/**
 * Verrou de première connexion (RG-19) : 423 tant que le mot de passe
 * temporaire n'est pas changé, et seulement sur les routes qui ne sont pas
 * dans la liste « hors verrou ».
 */
class VerrouPremiereConnexionFilterTest {

	private static final List<String> HORS_VERROU =
			List.of("/api/auth/**", "/api/health", "/error");

	private final ObjectMapper objectMapper = new ObjectMapper();

	private VerrouPremiereConnexionFilter filtre;

	@BeforeEach
	void initialiser() {
		filtre = new VerrouPremiereConnexionFilter(new LockProperties(HORS_VERROU), objectMapper);
	}

	@AfterEach
	void nettoyer() {
		SecurityContextHolder.clearContext();
	}

	/** Pose un principal connecté, verrouillé ou non. */
	private static void connecter(boolean motDePasseTemporaire) {
		var principal = new UtilisateurConnecte(1L, "claire@example.fr",
				RoleUtilisateur.MEDECIN, motDePasseTemporaire);
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(principal, null, List.of()));
	}

	private static class Resultat {
		final MockHttpServletResponse reponse = new MockHttpServletResponse();
		final MockFilterChain chaine = new MockFilterChain();
		boolean filtreParcouru;
	}

	private Resultat appeler(String chemin) throws Exception {
		var resultat = new Resultat();
		filtre.doFilter(new MockHttpServletRequest("GET", chemin), resultat.reponse,
				resultat.chaine);
		resultat.filtreParcouru = resultat.chaine.getRequest() != null;
		return resultat;
	}

	@Test
	void compteVerrouilleRecoit423SurUneRouteProtegee() throws Exception {
		connecter(true);

		var resultat = appeler("/api/admin/medecins");

		assertThat(resultat.reponse.getStatus()).isEqualTo(423);
		assertThat(resultat.reponse.getContentAsString()).contains("RG-19");
		assertThat(resultat.reponse.getContentType()).contains("application/json");
		// La chaîne n'est pas poursuivie : aucune action n'a lieu.
		assertThat(resultat.filtreParcouru).isFalse();
	}

	@Test
	void lesRoutesHorsVerrouRestentAccessibles() throws Exception {
		connecter(true);

		assertThat(appeler("/api/health").filtreParcouru).isTrue();
		assertThat(appeler("/api/auth/mot-de-passe").filtreParcouru).isTrue();
		assertThat(appeler("/error").filtreParcouru).isTrue();
	}

	@Test
	void compteAyantChangeSonMotDePassePasse() throws Exception {
		connecter(false);

		var resultat = appeler("/api/admin/medecins");

		assertThat(resultat.filtreParcouru).isTrue();
		assertThat(resultat.reponse.getStatus()).isEqualTo(200);
	}

	@Test
	void requeteSansAuthentificationPasse() throws Exception {
		// Personne de connecté : le verrou n'a rien à vérifier, c'est la chaîne
		// de sécurité qui répondra 401 sur une route protégée.
		var resultat = appeler("/api/admin/medecins");

		assertThat(resultat.filtreParcouru).isTrue();
	}
}
