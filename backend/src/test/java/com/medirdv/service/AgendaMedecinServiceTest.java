package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.dto.AgendaMedecinResponse;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.Patient;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.RendezVousRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Agenda du médecin (M2) : fenêtre jour/semaine dans le fuseau de la clinique
 * (RG-13), statuts actifs seulement (un annulé n'occupe pas de créneau),
 * identité issue du jeton (RG-12) et validation des paramètres.
 */
@ExtendWith(MockitoExtension.class)
class AgendaMedecinServiceTest {

	/** Mercredi 6 janvier 2027, 08:00 à Paris (07:00Z). */
	private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-01-06T07:00:00Z"),
			ZoneId.of("Europe/Paris"));

	private static final long MEDECIN_ID = 10L;

	@Mock
	private RendezVousRepository rendezVous;

	@Mock
	private MedecinRepository medecins;

	private AgendaMedecinService service;

	@BeforeEach
	void initialiser() {
		service = new AgendaMedecinService(rendezVous, medecins,
				new CliniqueProperties("Europe/Paris"), HORLOGE);
	}

	private RendezVous rdv(long id, String debut, StatutRendezVous statut) {
		var compteMedecin = new Utilisateur("karim@example.fr", "$2a$hash", "Benali", "Karim",
				RoleUtilisateur.MEDECIN, true, false);
		var medecin = new Medecin(compteMedecin, new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecin, "id", MEDECIN_ID);
		var comptePatient = new Utilisateur("claire@example.fr", "$2a$hash", "Martin", "Claire",
				RoleUtilisateur.PATIENT, true, false);
		ReflectionTestUtils.setField(comptePatient, "id", 5L);
		var patient = new Patient(comptePatient, "0600000000");
		ReflectionTestUtils.setField(patient, "utilisateurId", 5L);
		var rdv = new RendezVous(medecin, patient, Instant.parse(debut),
				Instant.parse(debut).plusSeconds(1800), "Contrôle", statut);
		ReflectionTestUtils.setField(rdv, "id", id);
		return rdv;
	}

	@Test
	void vueJourCouvreLaJourneeLocaleEtNeRenvoieQueLesStatutsActifs() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(true);
		var rdv = rdv(42L, "2027-01-06T08:00:00Z", StatutRendezVous.CONFIRME);
		given(rendezVous.trouverActifsDuMedecinEntre(eq(MEDECIN_ID),
				eq(Instant.parse("2027-01-05T23:00:00Z")),
				eq(Instant.parse("2027-01-06T23:00:00Z")), eq(StatutRendezVous.actifs())))
				.willReturn(List.of(rdv));

		var reponse = service.agenda(MEDECIN_ID, "2027-01-06", "JOUR");

		assertThat(reponse.fuseau()).isEqualTo("Europe/Paris");
		assertThat(reponse.dateDebut()).isEqualTo("2027-01-06");
		assertThat(reponse.dateFin()).isEqualTo("2027-01-06");
		assertThat(reponse.vue()).isEqualTo("JOUR");
		assertThat(reponse.rendezVous()).hasSize(1);
		assertThat(reponse.rendezVous().getFirst().id()).isEqualTo(42L);
		assertThat(reponse.rendezVous().getFirst().telephonePatient())
				.isEqualTo("0600000000");
		assertThat(reponse.rendezVous().getFirst().statut()).isEqualTo("CONFIRME");
	}

	@Test
	void vueSemaineCouvreDuLundiAuDimancheDansLeFuseauDeLaClinique() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(true);
		given(rendezVous.trouverActifsDuMedecinEntre(eq(MEDECIN_ID),
				eq(Instant.parse("2027-01-03T23:00:00Z")),
				eq(Instant.parse("2027-01-10T23:00:00Z")), eq(StatutRendezVous.actifs())))
				.willReturn(List.of());

		var reponse = service.agenda(MEDECIN_ID, "2027-01-06", "semaine");

		assertThat(reponse.dateDebut()).isEqualTo("2027-01-04");
		assertThat(reponse.dateFin()).isEqualTo("2027-01-10");
		assertThat(reponse.vue()).isEqualTo("SEMAINE");
		assertThat(reponse.rendezVous()).isEmpty();
	}

	@Test
	void sansDateNiVueUtiliseAujourdHuiEtSemaine() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(true);
		var capteurDebut = ArgumentCaptor.forClass(Instant.class);
		var capteurFin = ArgumentCaptor.forClass(Instant.class);
		given(rendezVous.trouverActifsDuMedecinEntre(eq(MEDECIN_ID),
				capteurDebut.capture(), capteurFin.capture(), eq(StatutRendezVous.actifs())))
				.willReturn(List.of());

		var reponse = service.agenda(MEDECIN_ID, null, null);

		assertThat(reponse.dateDebut()).isEqualTo("2027-01-04");
		assertThat(reponse.dateFin()).isEqualTo("2027-01-10");
		assertThat(capteurDebut.getValue()).isEqualTo(Instant.parse("2027-01-03T23:00:00Z"));
		assertThat(capteurFin.getValue()).isEqualTo(Instant.parse("2027-01-10T23:00:00Z"));
	}

	@Test
	void refuseUneDateOuUneVueInvalide() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(true);

		assertThatThrownBy(() -> service.agenda(MEDECIN_ID, "06/01/2027", "JOUR"))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("AAAA-MM-JJ");
		assertThatThrownBy(() -> service.agenda(MEDECIN_ID, "2027-01-06", "MOIS"))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("JOUR ou SEMAINE");
	}

	@Test
	void refuseUnMedecinInconnu() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(false);

		assertThatThrownBy(() -> service.agenda(MEDECIN_ID, "2027-01-06", "JOUR"))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Médecin introuvable");
	}
}
