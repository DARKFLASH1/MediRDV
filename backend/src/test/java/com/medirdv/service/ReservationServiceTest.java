package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreerRendezVousRequest;
import com.medirdv.dto.ReporterRendezVousRequest;
import com.medirdv.dto.ReserverPourPatientRequest;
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
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

	@Mock
	private UtilisateurRepository utilisateurs;

	private ReservationService service;
	private Medecin medecin;
	private Patient patient;

	@BeforeEach
	void initialiser() {
		service = new ReservationService(medecins, patients, disponibilites, rendezVous, historique,
				utilisateurs, new CliniqueProperties("Europe/Paris"),
				new ReservationProperties(56, 2), HORLOGE);

		var compteMedecin = new Utilisateur("karim@example.fr", "$2a$hash", "Benali", "Karim",
				RoleUtilisateur.MEDECIN, true, false);
		medecin = new Medecin(compteMedecin, new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecin, "id", MEDECIN_ID);

		var comptePatient = new Utilisateur("claire@example.fr", "$2a$hash", "Martin", "Claire",
				RoleUtilisateur.PATIENT, true, false);
		ReflectionTestUtils.setField(comptePatient, "id", PATIENT_ID);
		patient = new Patient(comptePatient, "0600000000");
		// En base, l'identifiant du patient est porté par @MapsId.
		ReflectionTestUtils.setField(patient, "utilisateurId", PATIENT_ID);
	}

	private RendezVous rendezVous(StatutRendezVous statut, String debut) {
		return rendezVousAvecId(42L, statut, debut);
	}

	private RendezVous rendezVousAvecId(long id, StatutRendezVous statut, String debut) {
		Instant debutInstant = Instant.parse(debut);
		var rdv = new RendezVous(medecin, patient, debutInstant,
				debutInstant.plus(30, ChronoUnit.MINUTES), "Contrôle", statut);
		ReflectionTestUtils.setField(rdv, "id", id);
		return rdv;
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

	@Test
	void annuleUnRendezVousReserveEtHistoriciseLAnnulation() {
		var rdv = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		var reponse = service.annuler(PATIENT_ID, 42L);

		assertThat(reponse.id()).isEqualTo(42L);
		assertThat(reponse.statut()).isEqualTo("ANNULE");
		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ANNULE);
		verify(rendezVous).save(rdv);

		// RG-16 : ancien statut RESERVE → ANNULE, auteur = patient connecté.
		var capteur = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(capteur.capture());
		var ligne = capteur.getValue();
		assertThat(ligne.getRendezVous()).isSameAs(rdv);
		assertThat(ligne.getAncienStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.ANNULE);
		assertThat(ligne.getAuteur()).isSameAs(patient.getUtilisateur());
	}

	@Test
	void annuleUnRendezVousConfirme() {
		var rdv = rendezVous(StatutRendezVous.CONFIRME, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		var reponse = service.annuler(PATIENT_ID, 42L);

		assertThat(reponse.statut()).isEqualTo("ANNULE");
		verify(historique).save(any(HistoriqueStatut.class));
	}

	@Test
	void accepteUneAnnulationAExactementDeuxHeuresDuDebut() {
		// HORLOGE = 07:00Z ; début à 09:00Z = exactement 2 h plus tard.
		var rdv = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T09:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		var reponse = service.annuler(PATIENT_ID, 42L);

		assertThat(reponse.statut()).isEqualTo("ANNULE");
		verify(rendezVous).save(rdv);
	}

	@Test
	void refuseUneAnnulationAMoinsDeDeuxHeuresDuDebut() {
		// 08:59:59Z : une seconde de moins que les 2 h requises.
		var rdv = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T08:59:59Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.annuler(PATIENT_ID, 42L))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("2 h")
				.satisfies(e -> verifieRegle(e, "RG-02"));

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(rendezVous, never()).save(any());
		verifyNoInteractions(historique);
	}

	@ParameterizedTest
	@EnumSource(value = StatutRendezVous.class,
			names = {"ARRIVE", "TERMINE", "ABSENT", "ANNULE"})
	void refuseUneAnnulationDepuisUnStatutNonAnnulable(StatutRendezVous statut) {
		// Choix d'un début à moins de 2 h pour prouver que RG-04 est
		// contrôlée avant RG-02 : le refus cite la transition, pas le délai.
		var rdv = rendezVous(statut, "2027-01-04T08:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.annuler(PATIENT_ID, 42L))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining(statut.name())
				.satisfies(e -> verifieRegle(e, "RG-04"));

		assertThat(rdv.getStatut()).isEqualTo(statut);
		verify(rendezVous, never()).save(any());
		verifyNoInteractions(historique);
	}

	@Test
	void refuseDAnnulerLeRendezVousDUnAutrePatient() {
		// Le rendez-vous existe mais appartient à un autre patient : traité
		// comme introuvable (RG-12), sans révéler son existence.
		var rdv = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.annuler(999L, 42L))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");

		verify(rendezVous, never()).save(any());
		verifyNoInteractions(historique);
	}

	@Test
	void refuseDAnnulerUnRendezVousInconnu() {
		given(rendezVous.findById(999L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.annuler(PATIENT_ID, 999L))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");

		verify(rendezVous, never()).save(any());
		verifyNoInteractions(historique);
	}

	private void stubReportReussi(RendezVous ancien) {
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(false);
		given(rendezVous.existeChevauchementPatient(eq(PATIENT_ID), any(), any(), anyCollection()))
				.willReturn(false);
	}

	@ParameterizedTest
	@EnumSource(value = StatutRendezVous.class, names = {"RESERVE", "CONFIRME"})
	void reporteUnRendezVousVersUnNouveauCreneauEtHistoriciseLesDeuxOperations(
			StatutRendezVous statutInitial) {
		// Ancien rendez-vous à 10:00Z (3 h après HORLOGE), nouveau créneau à
		// 08:30Z (= 09:30 à Paris, aligné sur la plage 09:00-10:00 locale).
		var ancien = rendezVous(statutInitial, "2027-01-04T10:00:00Z");
		stubReportReussi(ancien);

		var reponse = service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z")));

		assertThat(reponse.statut()).isEqualTo("RESERVE");
		assertThat(reponse.debut()).isEqualTo("2027-01-04T08:30:00Z");
		assertThat(reponse.fin()).isEqualTo("2027-01-04T09:00:00Z");
		// Le motif de l'ancien rendez-vous est conservé.
		assertThat(reponse.motif()).isEqualTo("Contrôle");

		// RG-06 : l'ancien est annulé, le nouveau est créé (deux écritures).
		var capteurRdv = ArgumentCaptor.forClass(RendezVous.class);
		verify(rendezVous, times(2)).saveAndFlush(capteurRdv.capture());
		var capturesRdv = capteurRdv.getAllValues();
		assertThat(capturesRdv.get(0)).isSameAs(ancien);
		assertThat(capturesRdv.get(0).getStatut()).isEqualTo(StatutRendezVous.ANNULE);
		var nouveau = capturesRdv.get(1);
		assertThat(nouveau.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(nouveau.getDebut()).isEqualTo(Instant.parse("2027-01-04T08:30:00Z"));
		assertThat(nouveau.getMotif()).isEqualTo("Contrôle");

		// RG-16 : création du nouveau puis annulation de l'ancien, dans la
		// même transaction.
		var capteurHistorique = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique, times(2)).save(capteurHistorique.capture());
		var lignes = capteurHistorique.getAllValues();
		assertThat(lignes.get(0).getRendezVous()).isSameAs(nouveau);
		assertThat(lignes.get(0).getAncienStatut()).isNull();
		assertThat(lignes.get(0).getNouveauStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(lignes.get(1).getRendezVous()).isSameAs(ancien);
		assertThat(lignes.get(1).getAncienStatut()).isEqualTo(statutInitial);
		assertThat(lignes.get(1).getNouveauStatut()).isEqualTo(StatutRendezVous.ANNULE);
		assertThat(lignes.get(1).getAuteur()).isSameAs(patient.getUtilisateur());
	}

	@Test
	void accepteUnReportAExactementDeuxHeuresDuDebut() {
		// HORLOGE = 07:00Z ; ancien début à 09:00Z = exactement 2 h plus tard.
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T09:00:00Z");
		stubReportReussi(ancien);

		var reponse = service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z")));

		assertThat(reponse.statut()).isEqualTo("RESERVE");
		verify(historique, times(2)).save(any(HistoriqueStatut.class));
	}

	@Test
	void refuseUnReportAMoinsDeDeuxHeuresDuDebut() {
		// 08:59:59Z : une seconde de moins que les 2 h requises sur l'ancien.
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T08:59:59Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));

		assertThatThrownBy(() -> service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z"))))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("2 h")
				.satisfies(e -> verifieRegle(e, "RG-02"));

		assertThat(ancien.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(rendezVous, never()).saveAndFlush(any());
		verifyNoInteractions(historique, medecins, disponibilites);
	}

	@ParameterizedTest
	@EnumSource(value = StatutRendezVous.class,
			names = {"ARRIVE", "TERMINE", "ABSENT", "ANNULE"})
	void refuseDeReporterUnRendezVousDepuisUnStatutNonReportable(StatutRendezVous statut) {
		var ancien = rendezVous(statut, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));

		assertThatThrownBy(() -> service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z"))))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining(statut.name())
				.satisfies(e -> verifieRegle(e, "RG-04"));

		verify(rendezVous, never()).saveAndFlush(any());
		verifyNoInteractions(historique);
	}

	@Test
	void refuseDeReporterLeRendezVousDUnAutrePatient() {
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));

		assertThatThrownBy(() -> service.reporter(999L, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z"))))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");

		verify(rendezVous, never()).saveAndFlush(any());
		verifyNoInteractions(medecins, disponibilites);
		verifyNoInteractions(historique);
	}

	@Test
	void refuseUnReportSurUnCreneauNonAligne() {
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		stubPlageLundiMatin();

		// 08:15Z = 09:15 à Paris, non aligné sur le découpage de 30 min.
		assertThatThrownBy(() -> service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:15:00Z"))))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> verifieRegle(e, "RG-15"));

		verifyNoInteractions(historique);
	}

	@Test
	void refuseUnReportSurUnCreneauDejaPrisParLeMedecin() {
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(true);

		assertThatThrownBy(() -> service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z"))))
				.isInstanceOf(ConflitRendezVous.class)
				.hasMessageContaining("plus disponible")
				.satisfies(e -> verifieRegle(e, "RG-01"));
	}

	@Test
	void refuseUnReportQuiChevaucheUnAutreRendezVousDuPatient() {
		var ancien = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(ancien));
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		stubPlageLundiMatin();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(false);
		given(rendezVous.existeChevauchementPatient(eq(PATIENT_ID), any(), any(), anyCollection()))
				.willReturn(true);

		assertThatThrownBy(() -> service.reporter(PATIENT_ID, 42L,
				new ReporterRendezVousRequest(MEDECIN_ID, Instant.parse("2027-01-04T08:30:00Z"))))
				.isInstanceOf(ConflitRendezVous.class)
				.hasMessageContaining("déjà un rendez-vous")
				.satisfies(e -> verifieRegle(e, "RG-03"));
	}

	@Test
	void listeLesRendezVousEnDeuxSectionsTrieesEtAvecLeFuseauDeLaClinique() {
		// HORLOGE = 2027-01-04 07:00Z. Sont à venir : les rendez-vous non clos
		// dont la fin est postérieure à maintenant ; les autres sont passés.
		var reserveTard = rendezVousAvecId(1L, StatutRendezVous.RESERVE,
				"2027-01-04T10:00:00Z");
		var confirmeTot = rendezVousAvecId(2L, StatutRendezVous.CONFIRME,
				"2027-01-04T09:00:00Z");
		var arriveEnCours = rendezVousAvecId(3L, StatutRendezVous.ARRIVE,
				"2027-01-04T06:45:00Z");
		var annuleFutur = rendezVousAvecId(4L, StatutRendezVous.ANNULE,
				"2027-01-05T09:00:00Z");
		var terminePasse = rendezVousAvecId(5L, StatutRendezVous.TERMINE,
				"2027-01-03T09:00:00Z");
		var absentPasse = rendezVousAvecId(6L, StatutRendezVous.ABSENT,
				"2027-01-02T09:00:00Z");
		given(rendezVous.trouverParPatient(PATIENT_ID)).willReturn(List.of(
				reserveTard, confirmeTot, arriveEnCours, annuleFutur, terminePasse,
				absentPasse));

		var reponse = service.lister(PATIENT_ID);

		assertThat(reponse.fuseau()).isEqualTo("Europe/Paris");
		// À venir : du plus proche au plus lointain.
		assertThat(reponse.aVenir()).extracting(r -> r.id())
				.containsExactly(3L, 2L, 1L);
		// Passés : du plus récent au plus ancien.
		assertThat(reponse.passes()).extracting(r -> r.id())
				.containsExactly(4L, 5L, 6L);
		// Contenu complet : médecin, spécialité, motif, statut, horaires UTC.
		var premier = reponse.aVenir().get(0);
		assertThat(premier.nomMedecin()).isEqualTo("Benali");
		assertThat(premier.prenomMedecin()).isEqualTo("Karim");
		assertThat(premier.specialite()).isEqualTo("Cardiologie");
		assertThat(premier.motif()).isEqualTo("Contrôle");
		assertThat(premier.statut()).isEqualTo("ARRIVE");
		assertThat(premier.debut()).isEqualTo("2027-01-04T06:45:00Z");
	}

	@Test
	void listeLesRendezVousDuPatientConnecteUniquement() {
		given(rendezVous.trouverParPatient(PATIENT_ID)).willReturn(List.of());

		var reponse = service.lister(PATIENT_ID);

		assertThat(reponse.aVenir()).isEmpty();
		assertThat(reponse.passes()).isEmpty();
		verify(rendezVous).trouverParPatient(PATIENT_ID);
	}

	@Test
	void consulteUnRendezVousDuPatientConnecte() {
		var rdv = rendezVous(StatutRendezVous.CONFIRME, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		var reponse = service.consulter(PATIENT_ID, 42L);

		assertThat(reponse.id()).isEqualTo(42L);
		assertThat(reponse.statut()).isEqualTo("CONFIRME");
		assertThat(reponse.motif()).isEqualTo("Contrôle");
	}

	@Test
	void refuseDeConsulterLeRendezVousDUnAutrePatient() {
		// RG-12 : un rendez-vous d'autrui est traité comme introuvable (404).
		var rdv = rendezVous(StatutRendezVous.RESERVE, "2027-01-04T10:00:00Z");
		given(rendezVous.findById(42L)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.consulter(999L, 42L))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");
	}

	// ---------------------------------------------------------------------
	// SE5 : réservation pour un patient par le secrétariat
	// ---------------------------------------------------------------------

	private static final long SECRETAIRE_ID = 77L;

	private static ReserverPourPatientRequest demandeSecrtaire(String debut, String motif) {
		return new ReserverPourPatientRequest(PATIENT_ID, MEDECIN_ID, Instant.parse(debut), motif);
	}

	private Utilisateur stubSecretaire() {
		var secretaire = new Utilisateur("secretariat@example.fr", "$2a$hash", "Secur", "Taire",
				RoleUtilisateur.SECRETAIRE, true, false);
		ReflectionTestUtils.setField(secretaire, "id", SECRETAIRE_ID);
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(secretaire));
		return secretaire;
	}

	@Test
	void uneSecretaireReservePourUnPatientEtHistoriciseAvecSonIdentite() {
		stubMedecinEtPatient();
		stubPlageLundiMatin();
		var secretaire = stubSecretaire();
		given(rendezVous.existeChevauchementMedecin(eq(MEDECIN_ID), any(), any(), anyCollection()))
				.willReturn(false);
		given(rendezVous.existeChevauchementPatient(eq(PATIENT_ID), any(), any(), anyCollection()))
				.willReturn(false);

		// SE5 : la secrétaire réserve pour le patient qui appelle.
		var reponse = service.reserverPourPatient(SECRETAIRE_ID,
				demandeSecrtaire("2027-01-04T08:00:00Z", "  Douleur abdominale  "));

		assertThat(reponse.statut()).isEqualTo("RESERVE");
		assertThat(reponse.patientId()).isEqualTo(PATIENT_ID);
		assertThat(reponse.motif()).isEqualTo("Douleur abdominale");

		var capteurRdv = ArgumentCaptor.forClass(RendezVous.class);
		verify(rendezVous).saveAndFlush(capteurRdv.capture());
		assertThat(capteurRdv.getValue().getStatut()).isEqualTo(StatutRendezVous.RESERVE);

		// RG-16 : la création est historisée avec la secrétaire comme auteur,
		// pas le patient.
		var capteurHistorique = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(capteurHistorique.capture());
		var ligne = capteurHistorique.getValue();
		assertThat(ligne.getAncienStatut()).isNull();
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(ligne.getAuteur()).isSameAs(secretaire);
	}

	@Test
	void refuseLaReservationDuSecretairePourUnPatientInconnu() {
		// Point ouvert 3 : un patient sans compte n'est pas en base.
		given(medecins.findById(MEDECIN_ID)).willReturn(Optional.of(medecin));
		given(patients.findById(PATIENT_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.reserverPourPatient(SECRETAIRE_ID,
				demandeSecrtaire("2027-01-04T08:00:00Z", "Contrôle")))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Patient introuvable");

		verifyNoInteractions(rendezVous, historique);
	}

	@Test
	void refuseLaReservationDuSecretaireSansMotif() {
		// RG-14 : mêmes contrôles que la réservation par le patient — le motif
		// est vérifié avant tout accès base.
		assertThatThrownBy(() -> service.reserverPourPatient(SECRETAIRE_ID,
				demandeSecrtaire("2027-01-04T08:00:00Z", "   ")))
				.satisfies(e -> verifieRegle(e, "RG-14"));

		verifyNoInteractions(medecins, patients, rendezVous, historique);
	}
}
