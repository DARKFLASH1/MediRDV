package com.medirdv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.MesRendezVousResponse;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.ReporterRendezVousRequest;
import java.util.List;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ConflitRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.ReservationService;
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
 * Endpoint de réservation (P4) : 201, validation du motif (RG-14), rôle
 * PATIENT exigé (RG-12), erreurs métier (RG-15, RG-18) en 400 et conflits
 * (RG-01, RG-03) en 409 avec la référence de règle.
 */
@WebMvcTest(controllers = RendezVousController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class RendezVousControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private ReservationService reservationService;

	private static final String DEMANDE_VALIDE = """
			{"medecinId": 10, "debut": "2027-01-04T08:00:00Z", "motif": "Consultation de contrôle"}""";

	/** Jeton signé pour un compte du rôle donné (id fixe : entité non persistée). */
	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 5L);
		return jwtService.generer(compte);
	}

	private static RendezVousResponse reponse() {
		return new RendezVousResponse(99L, 10L, "Benali", "Karim", "Cardiologie", 5L, "Martin",
				"Claire", "0600000000", "2027-01-04T08:00:00Z", "2027-01-04T08:30:00Z", "RESERVE",
				"Consultation de contrôle");
	}

	@Test
	void unPatientReserveUnCreneau() throws Exception {
		// L'identité du patient vient du jeton (5L), jamais du corps.
		given(reservationService.reserver(eq(5L), any(CreerRendezVousRequest.class)))
				.willReturn(reponse());

		mockMvc.perform(post("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("RESERVE"))
				.andExpect(jsonPath("$.debut").value("2027-01-04T08:00:00Z"))
				.andExpect(jsonPath("$.specialite").value("Cardiologie"));
	}

	@Test
	void unMotifVideEstRefuseEn400SansAppelerLeService() throws Exception {
		mockMvc.perform(post("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"medecinId": 10, "debut": "2027-01-04T08:00:00Z", "motif": "   "}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("motif"));

		verifyNoInteractions(reservationService);
	}

	@Test
	void unMedecinNePeutPasReserverEnTantQuePatient() throws Exception {
		mockMvc.perform(post("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isForbidden());

		verifyNoInteractions(reservationService);
	}

	@Test
	void sansJetonLaReservationEstRefuseeEn401() throws Exception {
		mockMvc.perform(post("/api/rendez-vous")
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unCreneauDejaReserveRenvoie409AvecLaRegleRG01() throws Exception {
		given(reservationService.reserver(eq(5L), any(CreerRendezVousRequest.class)))
				.willThrow(new ConflitRendezVous("RG-01",
						"Ce créneau n'est plus disponible : choisissez-en un autre"));

		mockMvc.perform(post("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RG-01"))
				.andExpect(jsonPath("$.message").value(
						"Ce créneau n'est plus disponible : choisissez-en un autre"));
	}

	@Test
	void unPatientAnnuleSonRendezVous() throws Exception {
		given(reservationService.annuler(5L, 99L)).willReturn(new RendezVousResponse(99L, 10L,
				"Benali", "Karim", "Cardiologie", 5L, "Martin", "Claire", "0600000000",
				"2027-01-04T08:00:00Z", "2027-01-04T08:30:00Z", "ANNULE",
				"Consultation de contrôle"));

		mockMvc.perform(delete("/api/rendez-vous/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("ANNULE"));
	}

	@Test
	void uneAnnulationAMoinsDeDeuxHeuresRenvoie400AvecRG02() throws Exception {
		given(reservationService.annuler(5L, 99L)).willThrow(new ExceptionMetier("RG-02",
				"Annulation impossible : un rendez-vous ne peut être annulé que jusqu'à 2 h avant son début"));

		mockMvc.perform(delete("/api/rendez-vous/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-02"))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2 h")));
	}

	@Test
	void annulerUnRendezVousInconnuOuDUnAutrePatientRenvoie404() throws Exception {
		given(reservationService.annuler(5L, 404L))
				.willThrow(new RessourceIntrouvable("Rendez-vous introuvable"));

		mockMvc.perform(delete("/api/rendez-vous/404")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Rendez-vous introuvable"));
	}

	@Test
	void unMedecinNePeutPasAnnulerLeRendezVousDunPatient() throws Exception {
		mockMvc.perform(delete("/api/rendez-vous/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(reservationService);
	}

	@Test
	void unCreneauInvalideRenvoie400AvecLaRegleRG15() throws Exception {
		given(reservationService.reserver(eq(5L), any(CreerRendezVousRequest.class)))
				.willThrow(new ExceptionMetier("RG-15", "Ce créneau est déjà passé"));

		mockMvc.perform(post("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_VALIDE))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-15"));
	}

	private static final String DEMANDE_REPORT = """
			{"medecinId": 10, "debut": "2027-01-05T08:00:00Z"}""";

	@Test
	void unPatientReporteSonRendezVousSurUnNouveauCreneau() throws Exception {
		given(reservationService.reporter(eq(5L), eq(99L),
				eq(new ReporterRendezVousRequest(10L, java.time.Instant.parse("2027-01-05T08:00:00Z")))))
				.willReturn(new RendezVousResponse(100L, 10L, "Benali", "Karim",
						"Cardiologie", 5L, "Martin", "Claire", "0600000000",
						"2027-01-05T08:00:00Z", "2027-01-05T08:30:00Z", "RESERVE",
						"Consultation de contrôle"));

		mockMvc.perform(post("/api/rendez-vous/99/report")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_REPORT))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(100))
				.andExpect(jsonPath("$.debut").value("2027-01-05T08:00:00Z"))
				.andExpect(jsonPath("$.statut").value("RESERVE"));
	}

	@Test
	void unReportSansDebutNiMedecinRenvoie400() throws Exception {
		mockMvc.perform(post("/api/rendez-vous/99/report")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[*].champ").value(
						org.hamcrest.Matchers.hasItems("medecinId", "debut")));

		verifyNoInteractions(reservationService);
	}

	@Test
	void unReportAMoinsDeDeuxHeuresRenvoie400AvecRG02() throws Exception {
		given(reservationService.reporter(eq(5L), eq(99L), any(ReporterRendezVousRequest.class)))
				.willThrow(new ExceptionMetier("RG-02",
						"Report impossible : un rendez-vous ne peut être reporté que jusqu'à 2 h avant son début"));

		mockMvc.perform(post("/api/rendez-vous/99/report")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_REPORT))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-02"));
	}

	@Test
	void unReportSurUnCreneauPrisRenvoie409AvecRG01() throws Exception {
		given(reservationService.reporter(eq(5L), eq(99L), any(ReporterRendezVousRequest.class)))
				.willThrow(new ConflitRendezVous("RG-01",
						"Ce créneau n'est plus disponible : choisissez-en un autre"));

		mockMvc.perform(post("/api/rendez-vous/99/report")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_REPORT))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("RG-01"));
	}

	@Test
	void unMedecinNePeutPasReporterLeRendezVousDunPatient() throws Exception {
		mockMvc.perform(post("/api/rendez-vous/99/report")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(DEMANDE_REPORT))
				.andExpect(status().isForbidden());

		verifyNoInteractions(reservationService);
	}

	@Test
	void unPatientConsulteSesRendezVousEnDeuxSections() throws Exception {
		given(reservationService.lister(5L)).willReturn(new MesRendezVousResponse(
				"Europe/Paris", List.of(reponse()), List.of()));

		mockMvc.perform(get("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fuseau").value("Europe/Paris"))
				.andExpect(jsonPath("$.aVenir[0].id").value(99))
				.andExpect(jsonPath("$.aVenir[0].specialite").value("Cardiologie"))
				.andExpect(jsonPath("$.aVenir[0].motif").value("Consultation de contrôle"))
				.andExpect(jsonPath("$.passes").isArray());
	}

	@Test
	void unPatientConsulteUnDeSesRendezVous() throws Exception {
		given(reservationService.consulter(5L, 99L)).willReturn(reponse());

		mockMvc.perform(get("/api/rendez-vous/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("RESERVE"));
	}

	@Test
	void consulterLeRendezVousDUnAutrePatientRenvoie404() throws Exception {
		given(reservationService.consulter(5L, 99L))
				.willThrow(new RessourceIntrouvable("Rendez-vous introuvable"));

		mockMvc.perform(get("/api/rendez-vous/99")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Rendez-vous introuvable"));
	}

	@Test
	void unMedecinNePeutPasConsulterLesRendezVousDunPatient() throws Exception {
		mockMvc.perform(get("/api/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(reservationService);
	}
}
