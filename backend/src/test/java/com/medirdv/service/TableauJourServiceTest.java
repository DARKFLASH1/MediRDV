package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;

import com.medirdv.config.CliniqueProperties;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Tableau du jour du secrétariat (SE1) : journée dans le fuseau de la
 * clinique (RG-13), tous les médecins et tous les statuts par défaut,
 * filtres optionnels et validation des paramètres.
 */
@ExtendWith(MockitoExtension.class)
class TableauJourServiceTest {

	/** Mercredi 6 janvier 2027, 08:00 à Paris (07:00Z). */
	private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-01-06T07:00:00Z"),
			ZoneId.of("Europe/Paris"));

	private static final long MEDECIN_ID = 10L;

	@Mock
	private RendezVousRepository rendezVous;

	@Mock
	private MedecinRepository medecins;

	private TableauJourService service;

	@BeforeEach
	void initialiser() {
		service = new TableauJourService(rendezVous, medecins,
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
	void sansParametreCouvreLaJourneeLocaleTousLesMedecinsEtTousLesStatuts() {
		var rdv = rdv(42L, "2027-01-06T08:00:00Z", StatutRendezVous.ABSENT);
		given(rendezVous.trouverDuJourEntre(
				eq(Instant.parse("2027-01-05T23:00:00Z")),
				eq(Instant.parse("2027-01-06T23:00:00Z")),
				eq(List.of(StatutRendezVous.values())), isNull()))
				.willReturn(List.of(rdv));

		var reponse = service.tableau(null, null, null);

		assertThat(reponse.fuseau()).isEqualTo("Europe/Paris");
		assertThat(reponse.date()).isEqualTo("2027-01-06");
		assertThat(reponse.rendezVous()).hasSize(1);
		assertThat(reponse.rendezVous().getFirst().id()).isEqualTo(42L);
		assertThat(reponse.rendezVous().getFirst().statut()).isEqualTo("ABSENT");
		assertThat(reponse.rendezVous().getFirst().telephonePatient())
				.isEqualTo("0600000000");
	}

	@Test
	void lesFiltresMedecinEtStatutSontTransmisAuRepository() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(true);
		given(rendezVous.trouverDuJourEntre(
				eq(Instant.parse("2027-01-05T23:00:00Z")),
				eq(Instant.parse("2027-01-06T23:00:00Z")),
				eq(List.of(StatutRendezVous.CONFIRME)), eq(MEDECIN_ID)))
				.willReturn(List.of(rdv(7L, "2027-01-06T09:00:00Z",
						StatutRendezVous.CONFIRME)));

		var reponse = service.tableau("2027-01-06", MEDECIN_ID, "confirme");

		assertThat(reponse.date()).isEqualTo("2027-01-06");
		assertThat(reponse.rendezVous()).hasSize(1);
		assertThat(reponse.rendezVous().getFirst().statut()).isEqualTo("CONFIRME");
	}

	@Test
	void refuseUneDateOuUnStatutInvalide() {
		assertThatThrownBy(() -> service.tableau("06/01/2027", null, null))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("AAAA-MM-JJ");
		assertThatThrownBy(() -> service.tableau("2027-01-06", null, "EN_COURS"))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("RESERVE, CONFIRME, ARRIVE, TERMINE, ANNULE ou ABSENT");
	}

	@Test
	void refuseUnMedecinInconnu() {
		given(medecins.existsById(MEDECIN_ID)).willReturn(false);

		assertThatThrownBy(() -> service.tableau("2027-01-06", MEDECIN_ID, null))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Médecin introuvable");
	}
}
