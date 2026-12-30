package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.Patient;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ConflitRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.PatientRepository;
import com.medirdv.repository.RendezVousRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Règles de réservation (P4, sprint S4), testées sans base :
 * RG-18 (médecin désactivé), RG-15 (créneau passé, hors horizon, hors
 * disponibilité ou non aligné), RG-14 (motif), RG-01 / RG-03 (chevauchement
 * médecin / patient) et RG-16 (historisation de la création).
 */
@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

	/** Lundi 4 janvier 2027, 08:00 en Europe/Paris (07:00Z, hiver). */
	private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-01-04T07:00:00Z"),
			ZoneId.of("Europe/Paris"));

	private static final long MEDECIN_ID = 10L;
	private static final long PATIENT_ID = 5L;

	@Mock
	private MedecinRepository medecins;

	@Mock
	private PatientRepository patients;

	@Mock
	private DisponibiliteRepository disponibilites;

	@Mock
	private RendezVousRepository rendezVous;

	@Mock
	private HistoriqueStatutRepository historique;

	private ReservationService service;
	private Medecin medecin;
	private Patient patient;

	@BeforeEach
	void initialiser() {
		service = new ReservationService(medecins, patients, disponibilites, rendezVous, historique,
				new CliniqueProperties("Europe/Paris"), new ReservationProperties(56), HORLOGE);

		var compteMedecin = new Utilisateur("karim@example.fr", "$2a$hash", "Benali", "Karim",
				RoleUtilisateur.MEDECIN, true, false);
		medecin = new Medecin(compteMedecin, new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecin, "id", MEDECIN_ID);

		var comptePatient = new Utilisateur("claire@example.fr", "$2a$hash", "Martin", "Claire",
				RoleUtilisateur.PATIENT, true, false);
		ReflectionTestUtils.setField(comptePatient, "id", PATIENT_ID);
		patient = new Patient(comptePatient, "0600000000");
	}

	private static CreerRendezVousRequest demande(String debut, String motif) {
		return new CreerRendezVousRequest(MEDECIN_ID, Instant.parse(debut), motif);
	}

	private void stubMedecinEtPatient() {
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		given(patients.findById(PATIENT_ID)).willReturn(Optional.of(patient));
	}

	private void stubPlageLundiMatin() {
		var plage = new Disponibilite(medecin, 1, LocalTime.parse("09:00"),
				LocalTime.parse("10:00"));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(MEDECIN_ID))
				.willReturn(List.of(plage));
	}

	private static void verifieRegle(Throwable e, String regle) {
		assertThat(e).satisfies(ex -> {
			if (ex instanceof ExceptionMetier metier) {
				assertThat(metier.getCodeRegle()).isEqualTo(regle);
			} else if (ex instanceof ConflitRendezVous conflit) {
				assertThat(conflit.getCodeRegle()).isEqualTo(regle);
			} else {
				throw new AssertionError("Type d'exception inattendu : " + ex);
			}
		});
	}

	@Test
	void creationCreeUnRendezVousReserveEtHistoricise() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(false);
		given(rendezVous.existeChevauchementPatient(eq(PATIENT_ID), any(), any(), anyCollection()))
				.willReturn(false);

		// 09:00 heure de Paris = 08:00Z (hiver), créneau aligné sur 09:00.
		var reponse = service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "  Consultation de contrôle  "));

		assertThat(reponse.statut()).isEqualTo("RESERVE");
		assertThat(reponse.debut()).isEqualTo("2027-01-04T08:00:00Z");
		assertThat(reponse.fin()).isEqualTo("2027-01-04T08:30:00Z");
		assertThat(reponse.motif()).isEqualTo("Consultation de contrôle");
		assertThat(reponse.medecinId()).isEqualTo(MEDECIN_ID);
		assertThat(reponse.specialite()).isEqualTo("Cardiologie");

		var capteurRdv = ArgumentCaptor.forClass(RendezVous.class);
		verify(rendezVous).saveAndFlush(capteurRdv.capture());
		assertThat(capteurRdv.getValue().getStatut()).isEqualTo(StatutRendezVous.RESERVE);

		// RG-16 : la création est historisée (ancien statut vide → RESERVE).
		var capteurHistorique = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(capteurHistorique.capture());
		var ligne = capteurHistorique.getValue();
		assertThat(ligne.getAncienStatut()).isNull();
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(ligne.getAuteur()).isSameAs(patient.getUtilisateur());
	}

	@Test
	void refuseUnMedecinDesactive() {
		var compteInactif = new Utilisateur("karim@example.fr", "$2a$hash", "Benali", "Karim",
				RoleUtilisateur.MEDECIN, false, false);
		var medecinDesactive = new Medecin(compteInactif, new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecinDesactive, "id", MEDECIN_ID);
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecinDesactive));

		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "Contrôle")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-18"));

		verifyNoInteractions(patients);
		verify(rendezVous, never()).saveAndFlush(any());
	}

	@Test
	void refuseUnMedecinInconnu() {
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "Contrôle")))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Médecin introuvable");
	}

	@Test
	void refuseUnMotifVideOuTropLong() {
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "   ")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-14"));

		String tropLong = "a".repeat(256);
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", tropLong)))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-14"));

		verifyNoInteractions(medecins, patients, rendezVous, historique);
	}

	@Test
	void refuseUnCreneauPasse() {
		stubMedecinEtPatient();

		// 07:59Z = 08:59 à Paris, avant « maintenant » (07:00Z).
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T06:59:00Z", "Contrôle")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-15"));

		verifyNoInteractions(disponibilites, rendezVous, historique);
	}

	@Test
	void refuseUnCreneauAuDelaDeLHorizon() {
		stubMedecinEtPatient();
		// 8 semaines et 1 jour plus tard : hors horizon (ADR 0005).
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-03-02T08:00:00Z", "Contrôle")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("horizon")
				.satisfies(e -> verifieRegle(e, "RG-15"));

		verifyNoInteractions(disponibilites, rendezVous, historique);
	}

	@Test
	void refuseUnCreneauHorsDisponibilite() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();

		// 10:00Z = 11:00 à Paris, hors de la plage 09:00-10:00.
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T10:00:00Z", "Contrôle")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-15"));

		verifyNoInteractions(rendezVous, historique);
	}

	@Test
	void refuseUnCreneauNonAligne() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();

		// 09:15 à Paris (08:15Z) : commence dans la plage mais n'est pas
		// aligné sur le découpage en consultations de 30 min (09:00, 09:30).
		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:15:00Z", "Contrôle")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-15"));

		verifyNoInteractions(rendezVous, historique);
	}

	@Test
	void refuseUnCreneauDejaReserveParLeMedecin() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(true);

		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "Contrôle")))
				.isInstanceOf(ConflitRendezVous.class)
				.hasMessageContaining("plus disponible")
				.satisfies(e -> verifieRegle(e, "RG-01"));

		verify(rendezVous, never()).saveAndFlush(any());
		verify(rendezVous, never()).existeChevauchementPatient(anyLong(), any(), any(),
				anyCollection());
		verifyNoInteractions(historique);
	}

	@Test
	void refuseUnCreneauDejaOccupeParLePatientChezUnAutreMedecin() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(false);
		given(rendezVous.existeChevauchementPatient(eq(PATIENT_ID), any(), any(), anyCollection()))
				.willReturn(true);

		assertThatThrownBy(() -> service.reserver(PATIENT_ID,
				demande("2027-01-04T08:00:00Z", "Contrôle")))
				.isInstanceOf(ConflitRendezVous.class)
				.hasMessageContaining("déjà un rendez-vous")
				.satisfies(e -> verifieRegle(e, "RG-03"));

		verify(rendezVous, never()).saveAndFlush(any());
		verifyNoInteractions(historique);
	}
}
