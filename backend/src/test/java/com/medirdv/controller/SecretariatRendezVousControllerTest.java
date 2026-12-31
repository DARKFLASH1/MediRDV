package com.medirdv.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.ReserverPourPatientRequest;
import com.medirdv.dto.TableauJourResponse;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.security.JwtAuthenticationFilter;
import com.medirdv.security.JwtService;
import com.medirdv.security.SecurityConfig;
import com.medirdv.service.MarquageStatutService;
import com.medirdv.service.ReservationService;
import com.medirdv.service.TableauJourService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Endpoints du secrétariat (SE1 à SE5) : réservés au rôle SECRETAIRE (RG-12),
 * filtres optionnels transmis tels quels, refus en 403 pour les autres rôles,
 * 401 sans jeton et 400 pour un paramètre ou une transition invalide
 * (RG-04, RG-07, RG-14).
 */
@WebMvcTest(controllers = SecretariatRendezVousController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@ActiveProfiles("test")
class SecretariatRendezVousControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@MockitoBean
	private TableauJourService tableauService;

	@MockitoBean
	private MarquageStatutService statutService;

	@MockitoBean
	private ReservationService reservationService;

	private String jeton(RoleUtilisateur role) {
		var compte = new Utilisateur("compte@example.fr", "$2a$hash", "Nom", "Prenom",
				role, true, false);
		ReflectionTestUtils.setField(compte, "id", 5L);
		return jwtService.generer(compte);
	}

	private static TableauJourResponse reponse() {
		return new TableauJourResponse("Europe/Paris", "2027-01-06", List.of(
				new RendezVousResponse(99L, 10L, "Benali", "Karim", "Cardiologie", 8L,
						"Martin", "Claire", "0600000000", "2027-01-06T08:00:00Z",
						"2027-01-06T08:30:00Z", "ARRIVE", "Contrôle")));
	}

	@Test
	void uneSecretaireVoitLeTableauDuJourAvecSesFiltres() throws Exception {
		given(tableauService.tableau("2027-01-06", 10L, "CONFIRME")).willReturn(reponse());

		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.param("date", "2027-01-06")
						.param("medecinId", "10")
						.param("statut", "CONFIRME")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.fuseau").value("Europe/Paris"))
				.andExpect(jsonPath("$.date").value("2027-01-06"))
				.andExpect(jsonPath("$.rendezVous[0].id").value(99))
				.andExpect(jsonPath("$.rendezVous[0].statut").value("ARRIVE"))
				.andExpect(jsonPath("$.rendezVous[0].telephonePatient").value("0600000000"));
	}

	@Test
	void sansParametreLeServiceRecoitNullEtRenvoieLaJourneeComplete() throws Exception {
		given(tableauService.tableau(null, null, null))
				.willReturn(new TableauJourResponse("Europe/Paris", "2027-01-06", List.of()));

		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rendezVous").isEmpty());
	}

	@Test
	void unStatutInvalideRenvoie400AvecLeMessageMetier() throws Exception {
		given(tableauService.tableau(null, null, "EN_COURS"))
				.willThrow(new ExceptionMetier(null,
						"Statut invalide : utilisez RESERVE, CONFIRME, ARRIVE, TERMINE, ANNULE ou ABSENT"));

		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.param("statut", "EN_COURS")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(
						"Statut invalide : utilisez RESERVE, CONFIRME, ARRIVE, TERMINE, ANNULE ou ABSENT"));
	}

	@Test
	void unMedecinNePeutPasOuvrirLeTableauDuJour() throws Exception {
		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(tableauService);
	}

	@Test
	void unPatientNePeutPasOuvrirLeTableauDuJour() throws Exception {
		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(tableauService);
	}

	@Test
	void unAdministrateurNePeutPasOuvrirLeTableauDuJour() throws Exception {
		mockMvc.perform(get("/api/secretariat/rendez-vous")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.ADMIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(tableauService);
	}

	@Test
	void sansJetonLeTableauEstRefuseEn401() throws Exception {
		mockMvc.perform(get("/api/secretariat/rendez-vous"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(tableauService);
	}

	private static RendezVousResponse rendezVousArrive() {
		return new RendezVousResponse(99L, 10L, "Benali", "Karim", "Cardiologie", 8L,
				"Martin", "Claire", "0600000000", "2027-01-06T08:00:00Z",
				"2027-01-06T08:30:00Z", "ARRIVE", "Contrôle");
	}

	@Test
	void uneSecretaireMarqueUnPatientCommeArrive() throws Exception {
		given(statutService.marquerArrive(5L, 99L)).willReturn(rendezVousArrive());

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("ARRIVE"))
				.andExpect(jsonPath("$.telephonePatient").value("0600000000"));
	}

	@Test
	void uneTransitionInterditeRenvoie400AvecLaRegle() throws Exception {
		given(statutService.marquerArrive(5L, 99L)).willThrow(new ExceptionMetier("RG-04",
				"Seul un rendez-vous Réservé ou Confirmé peut être marqué arrivé "
						+ "(statut actuel : ARRIVE)"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-04"))
				.andExpect(jsonPath("$.message").value(
						"Seul un rendez-vous Réservé ou Confirmé peut être marqué arrivé "
								+ "(statut actuel : ARRIVE)"));
	}

	@Test
	void unConflitDeVerrouOptimisteRenvoie409() throws Exception {
		// Deux secrétaires marquent le même rendez-vous en même temps (RG-16) :
		// le verrou @Version tranche, la réponse doit être un 409 lisible.
		given(statutService.marquerArrive(5L, 99L))
				.willThrow(new ObjectOptimisticLockingFailureException(RendezVous.class, 99L));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value(
						"Ce rendez-vous vient d'être modifié par un autre utilisateur : "
								+ "réaffichez et réessayez"))
				.andExpect(jsonPath("$.code").doesNotExist());
	}

	@Test
	void uneSecretaireMarqueUnPatientCommeAbsent() throws Exception {
		given(statutService.marquerAbsent(5L, 99L)).willReturn(new RendezVousResponse(99L,
				10L, "Benali", "Karim", "Cardiologie", 8L, "Martin", "Claire", "0600000000",
				"2027-01-06T08:00:00Z", "2027-01-06T08:30:00Z", "ABSENT", "Contrôle"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/absence")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("ABSENT"));
	}

	@Test
	void uneAbsenceAvantLheureDebutRenvoie400AvecLaRegle() throws Exception {
		given(statutService.marquerAbsent(5L, 99L)).willThrow(new ExceptionMetier("RG-07",
				"L'absence ne peut être marquée qu'après l'heure de début du rendez-vous "
						+ "(début : 2027-01-06T09:00+01:00)"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/absence")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-07"));
	}

	@Test
	void uneSecretaireChangeLeStatutDUnRendezVous() throws Exception {
		given(statutService.changerStatut(5L, 99L, "CONFIRME"))
				.willReturn(new RendezVousResponse(99L, 10L, "Benali", "Karim",
						"Cardiologie", 8L, "Martin", "Claire", "0600000000",
						"2027-01-06T08:00:00Z", "2027-01-06T08:30:00Z", "CONFIRME",
						"Contrôle"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"statut\": \"CONFIRME\"}")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(99))
				.andExpect(jsonPath("$.statut").value("CONFIRME"));
	}

	@Test
	void uneTransitionInterditeRenvoie400AvecLesStatutsAutorises() throws Exception {
		given(statutService.changerStatut(5L, 99L, "TERMINE"))
				.willThrow(new ExceptionMetier("RG-04",
						"Transition interdite : RESERVE → TERMINE. Depuis RESERVE, les statuts "
								+ "autorisés sont : CONFIRME, ARRIVE, ABSENT, ANNULE"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"statut\": \"TERMINE\"}")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("RG-04"))
				.andExpect(jsonPath("$.message").value(
						"Transition interdite : RESERVE → TERMINE. Depuis RESERVE, les statuts "
								+ "autorisés sont : CONFIRME, ARRIVE, ABSENT, ANNULE"));
	}

	@Test
	void unStatutInconnuRenvoie400() throws Exception {
		given(statutService.changerStatut(5L, 99L, "EN_COURS"))
				.willThrow(new ExceptionMetier(null,
						"Statut invalide : utilisez CONFIRME, TERMINE ou ANNULE"));

		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"statut\": \"EN_COURS\"}")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").doesNotExist())
				.andExpect(jsonPath("$.message")
						.value("Statut invalide : utilisez CONFIRME, TERMINE ou ANNULE"));
	}

	@Test
	void unStatutAbsentDuCorpsRenvoie400() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("statut"));

		verifyNoInteractions(statutService);
	}

	@Test
	void uneSecretaireReservePourUnPatientEtRecoit201() throws Exception {
		given(reservationService.reserverPourPatient(eq(5L), any()))
				.willReturn(new RendezVousResponse(77L, 10L, "Benali", "Karim",
						"Cardiologie", 8L, "Martin", "Claire", "0600000000",
						"2027-01-11T08:00:00Z", "2027-01-11T08:30:00Z", "RESERVE",
						"Contrôle"));

		mockMvc.perform(post("/api/secretariat/rendez-vous")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"patientId": 8, "medecinId": 10,
								 "debut": "2027-01-11T08:00:00Z", "motif": "Contrôle"}""")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(77))
				.andExpect(jsonPath("$.statut").value("RESERVE"));

		// Le service reçoit bien l'identifiant du secrétaire connecté (RG-16).
		var captur = ArgumentCaptor.forClass(ReserverPourPatientRequest.class);
		verify(reservationService).reserverPourPatient(eq(5L), captur.capture());
		assertThat(captur.getValue().patientId()).isEqualTo(8L);
	}

	@Test
	void uneReservationSansPatientRenvoie400() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"medecinId": 10, "debut": "2027-01-11T08:00:00Z",
								 "motif": "Contrôle"}""")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.SECRETAIRE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.champs[0].champ").value("patientId"));

		verifyNoInteractions(reservationService);
	}

	@Test
	void unMedecinNePeutPasReserverPourUnPatient() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"patientId": 8, "medecinId": 10,
								 "debut": "2027-01-11T08:00:00Z", "motif": "Contrôle"}""")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(reservationService);
	}

	@Test
	void unMedecinNePeutPasMarquerUnPatientArrive() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(statutService);
	}

	@Test
	void unPatientNePeutPasMarquerUnPatientArrive() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.PATIENT)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(statutService);
	}

	@Test
	void sansJetonLArriveeEstRefuseeEn401() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/arrivee"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(statutService);
	}

	@Test
	void unMedecinNePeutPasChangerUnStatut() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"statut\": \"ANNULE\"}")
						.header("Authorization", "Bearer " + jeton(RoleUtilisateur.MEDECIN)))
				.andExpect(status().isForbidden());

		verifyNoInteractions(statutService);
	}

	@Test
	void sansJetonLeChangementDeStatutEstRefuseEn401() throws Exception {
		mockMvc.perform(post("/api/secretariat/rendez-vous/99/statut")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"statut\": \"ANNULE\"}"))
				.andExpect(status().isUnauthorized());

		verifyNoInteractions(statutService);
	}
}
