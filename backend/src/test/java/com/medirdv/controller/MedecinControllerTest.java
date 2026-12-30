package com.medirdv.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.CreneauxMedecinResponse;
import com.medirdv.dto.CreneauResponse;
import com.medirdv.dto.JourCreneauxResponse;
import com.medirdv.dto.MedecinResumeResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.ProfilMedecinService;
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
 * Endpoints du catalogue et des créneaux libres (P3) : codes HTTP (200/401/
 * 404), données du compte jamais renvoyées, et authentification exigée —
 * aucune règle de rôle n'est ici, la lecture libre est ouverte à tout compte
 * connecté (RG-12).
 */
@WebMvcTest(controllers = MedecinController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class MedecinControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ProfilMedecinService profilMedecinService;

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return jwtService.generer(compte);
	}

	@Test
	void unPatientListeLesMedecins() throws Exception {
		given(profilMedecinService.listerMedecins(null, null))
				.willReturn(List.of(new MedecinResumeResponse(10L, "Benali", "Karim",
						"Cardiologie")));

		mockMvc.perform(get("/api/medecins")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].nom").value("Benali"))
				.andExpect(jsonPath("$[0].specialite").value("Cardiologie"))
				// RG-12 : ni email ni autre donnée du compte dans le catalogue.
				.andExpect(jsonPath("$[0].email").doesNotExist());
	}

	@Test
	void unPatientRechercheParSpecialiteEtParNom() throws Exception {
		given(profilMedecinService.listerMedecins("Cardiologie", "ben"))
				.willReturn(List.of(new MedecinResumeResponse(10L, "Benali", "Karim",
						"Cardiologie")));

		mockMvc.perform(get("/api/medecins")
						.param("specialite", "Cardiologie")
						.param("nom", "ben")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].nom").value("Benali"));
	}

	@Test
	void unPatientConsulteLesCreneauxDunMedecin() throws Exception {
		given(profilMedecinService.creneaux(10L)).willReturn(new CreneauxMedecinResponse(10L,
				"Benali", "Karim", "Cardiologie", 30, "Europe/Paris",
				List.of(new JourCreneauxResponse("2027-01-04",
						List.of(new CreneauResponse("2027-01-04T08:00:00Z",
								"2027-01-04T08:30:00Z"))))));

		mockMvc.perform(get("/api/medecins/10/creneaux")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.medecinId").value(10))
				.andExpect(jsonPath("$.dureeConsultationMinutes").value(30))
				.andExpect(jsonPath("$.fuseau").value("Europe/Paris"))
				.andExpect(jsonPath("$.jours[0].date").value("2027-01-04"))
				.andExpect(jsonPath("$.jours[0].creneaux[0].debut").value("2027-01-04T08:00:00Z"));
	}

	@Test
	void unMedecinPeutConsulterLesAutres() throws Exception {
		// Pas de restriction de rôle sur la lecture : tout compte connecté
		// ouvre un profil, le rôle ne sert qu'à l'écriture (RG-12).
		given(profilMedecinService.creneaux(10L)).willReturn(new CreneauxMedecinResponse(10L,
				"Benali", "Karim", "Cardiologie", 30, "Europe/Paris", List.of()));

		mockMvc.perform(get("/api/medecins/10/creneaux")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.jours").isEmpty());
	}

	@Test
	void medecinInconnuRenvoie404() throws Exception {
		given(profilMedecinService.creneaux(999L))
				.willThrow(new RessourceIntrouvable("Médecin introuvable"));

		mockMvc.perform(get("/api/medecins/999/creneaux")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Médecin introuvable"));
	}

	@Test
	void requeteSansJetonRenvoie401() throws Exception {
		mockMvc.perform(get("/api/medecins")).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").exists());

		mockMvc.perform(get("/api/medecins/10/creneaux"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(profilMedecinService);
	}
}
