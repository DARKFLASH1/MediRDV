package com.medirdv.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.ClotureConsultationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Endpoint de clôture (M3) : l'identifiant du médecin vient du jeton (RG-12),
 * les rôles non-médecins sont refusés en 403, un mauvais statut en 400 avec la
 * règle (RG-04) et le rendez-vous d'un autre médecin en 404.
 */
@WebMvcTest(controllers = MedecinRendezVousController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class MedecinRendezVousControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ClotureConsultationService clotureService;

	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 5L);
		return jwtService.generer(compte);
	}

	private static RendezVousResponse reponse() {
		return new RendezVousResponse(99L, 5L, "Benali", "Karim", "Cardiologie", 8L,
				"Martin", "Claire", "0600000000", "2027-01-06T08:00:00Z",
				"2027-01-06T08:30:00Z", "TERMINE", "Contrôle");
	}

	@Test
	void unMedecinClotureSaConsultationAvecLIdentiteDuJeton() throws Exception {
		given(clotureService.terminer(5L, 99L)).willReturn(reponse());

		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("TERMINE"))
				.andExpect(jsonPath("$.motif").value("Contrôle"));
	}

	@Test
	void unRendezVousQuiNestPasArriveRenvoie400AvecLaRegle() throws Exception {
		given(clotureService.terminer(5L, 99L))
				.willThrow(new ExceptionMetier("RG-04",
						"Seul un rendez-vous ARRIVE peut être terminé (statut actuel : CONFIRME)"));

		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-04"))
				.andExpect(jsonPath("$.message").value(
						"Seul un rendez-vous ARRIVE peut être terminé (statut actuel : CONFIRME)"));
	}

	@Test
	void leRendezVousDunAutreMedecinRenvoie404() throws Exception {
		given(clotureService.terminer(5L, 99L))
				.willThrow(new RessourceIntrouvable("Rendez-vous introuvable"));

		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Rendez-vous introuvable"));
	}

	@Test
	void unPatientNePeutPasCloturerUneConsultation() throws Exception {
		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(clotureService);
	}

	@Test
	void unSecretaireNePeutPasCloturerUneConsultation() throws Exception {
		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(clotureService);
	}

	@Test
	void sansJetonLaClotureEstRefuseeEn401() throws Exception {
		mockMvc.perform(post("/api/medecin/rendez-vous/99/terminer"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(clotureService);
	}
}
