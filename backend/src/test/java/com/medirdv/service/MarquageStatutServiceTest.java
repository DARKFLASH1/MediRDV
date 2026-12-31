package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.entity.HistoriqueStatut;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.Patient;
import com.medirdv.entity.RendezVous;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.HistoriqueStatutRepository;
import com.medirdv.repository.RendezVousRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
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
 * Marquage des statuts par le secrétariat (SE2 et SE3) : RESERVE ou CONFIRME
 * → ARRIVE ou ABSENT uniquement (RG-04), jour du rendez-vous dans le fuseau
 * de la clinique et, pour l'absence, heure de début dépassée (RG-07), le
 * secrétaire étant l'auteur de l'historique (RG-16).
 */
@ExtendWith(MockitoExtension.class)
class MarquageStatutServiceTest {

	/** Mercredi 6 janvier 2027, 08:00 à Paris (07:00Z). */
	private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-01-06T07:00:00Z"),
			ZoneId.of("Europe/Paris"));

	private static final long RDV_ID = 42L;
	private static final long SECRETAIRE_ID = 7L;

	@Mock
	private RendezVousRepository rendezVous;

	@Mock
	private HistoriqueStatutRepository historique;

	@Mock
	private UtilisateurRepository utilisateurs;

	private MarquageStatutService service;

	@BeforeEach
	void initialiser() {
		service = new MarquageStatutService(rendezVous, historique, utilisateurs,
				new CliniqueProperties("Europe/Paris"), HORLOGE);
	}

	private Utilisateur compte(long id, String email, String nom, String prenom,
			RoleUtilisateur role) {
		var compte = new Utilisateur(email, "$2a$hash", nom, prenom, role, true, false);
		ReflectionTestUtils.setField(compte, "id", id);
		return compte;
	}

	/** Rendez-vous du {@code 6 janvier 2027} (jour de l'horloge) au statut donné. */
	private RendezVous rdv(StatutRendezVous statut) {
		return rdv(statut, Instant.parse("2027-01-06T08:00:00Z"));
	}

	private RendezVous rdv(StatutRendezVous statut, Instant debut) {
		var medecin = new Medecin(compte(10L, "karim@example.fr", "Benali", "Karim",
				RoleUtilisateur.MEDECIN), new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecin, "id", 10L);
		var comptePatient = compte(5L, "claire@example.fr", "Martin", "Claire",
				RoleUtilisateur.PATIENT);
		var patient = new Patient(comptePatient, "0600000000");
		ReflectionTestUtils.setField(patient, "utilisateurId", 5L);
		var rdv = new RendezVous(medecin, patient, debut, debut.plusSeconds(1800), "Contrôle",
				statut);
		ReflectionTestUtils.setField(rdv, "id", RDV_ID);
		return rdv;
	}

	private Utilisateur secretaire() {
		return compte(SECRETAIRE_ID, "lea@example.fr", "Roux", "Léa",
				RoleUtilisateur.SECRETAIRE);
	}

	@Test
	void unRendezVousReserveDuJourPasseAArriveEtEstHistorise() {
		var rdv = rdv(StatutRendezVous.RESERVE);
		var auteur = secretaire();
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(auteur));

		var reponse = service.marquerArrive(SECRETAIRE_ID, RDV_ID);

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ARRIVE);
		assertThat(reponse.id()).isEqualTo(RDV_ID);
		assertThat(reponse.statut()).isEqualTo("ARRIVE");
		verify(rendezVous).save(rdv);

		// RG-16 : une seule ligne RESERVE → ARRIVE, auteur = le secrétaire.
		var captur = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(captur.capture());
		var ligne = captur.getValue();
		assertThat(ligne.getRendezVous()).isSameAs(rdv);
		assertThat(ligne.getAncienStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.ARRIVE);
		assertThat(ligne.getAuteur()).isSameAs(auteur);
	}

	@Test
	void unRendezVousConfirmeDuJourPasseEgalementAArrive() {
		// RG-04 : la confirmation est facultative, les deux états donnent ARRIVE.
		var rdv = rdv(StatutRendezVous.CONFIRME);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(secretaire()));

		var reponse = service.marquerArrive(SECRETAIRE_ID, RDV_ID);

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ARRIVE);
		assertThat(reponse.statut()).isEqualTo("ARRIVE");
	}

	@Test
	void refuseLesStatutsInterditsParRg04() {
		// RG-04 : ARRIVE, TERMINE, ANNULE et ABSENT ne repassent pas à ARRIVE.
		for (StatutRendezVous statut : new StatutRendezVous[] { StatutRendezVous.ARRIVE,
				StatutRendezVous.TERMINE, StatutRendezVous.ANNULE, StatutRendezVous.ABSENT }) {
			var rdv = rdv(statut);
			given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

			assertThatThrownBy(() -> service.marquerArrive(SECRETAIRE_ID, RDV_ID))
					.isInstanceOf(ExceptionMetier.class)
					.hasMessageContaining(statut.name())
					.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
							.isEqualTo("RG-04"));

			assertThat(rdv.getStatut()).isEqualTo(statut);
		}
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUnRendezVousDUnAutreJour() {
		// RG-07 : le lendemain de l'horloge, même statut autorisé.
		var rdv = rdv(StatutRendezVous.RESERVE, Instant.parse("2027-01-07T08:00:00Z"));
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.marquerArrive(SECRETAIRE_ID, RDV_ID))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("jour du rendez-vous")
				.hasMessageContaining("2027-01-07")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-07"));

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void unRendezVousReserveDuJourPasseAAbsentApresLheureDebutEtEstHistorise() {
		// 06:00Z = 07:00 à Paris : l'heure de début (07:00Z) est dépassée.
		var rdv = rdv(StatutRendezVous.RESERVE, Instant.parse("2027-01-06T06:00:00Z"));
		var auteur = secretaire();
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(auteur));

		var reponse = service.marquerAbsent(SECRETAIRE_ID, RDV_ID);

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ABSENT);
		assertThat(reponse.id()).isEqualTo(RDV_ID);
		assertThat(reponse.statut()).isEqualTo("ABSENT");
		verify(rendezVous).save(rdv);

		// RG-16 : une seule ligne RESERVE → ABSENT, auteur = le secrétaire.
		var captur = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(captur.capture());
		var ligne = captur.getValue();
		assertThat(ligne.getRendezVous()).isSameAs(rdv);
		assertThat(ligne.getAncienStatut()).isEqualTo(StatutRendezVous.RESERVE);
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.ABSENT);
		assertThat(ligne.getAuteur()).isSameAs(auteur);
	}

	@Test
	void unRendezVousConfirmeDuJourPasseEgalementAAbsent() {
		// RG-04 : la confirmation est facultative, les deux états donnent ABSENT.
		var rdv = rdv(StatutRendezVous.CONFIRME, Instant.parse("2027-01-06T06:00:00Z"));
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(secretaire()));

		var reponse = service.marquerAbsent(SECRETAIRE_ID, RDV_ID);

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ABSENT);
		assertThat(reponse.statut()).isEqualTo("ABSENT");
	}

	@Test
	void refuseUneAbsenceAvantLheureDebut() {
		// RG-07 : horloge à 07:00Z, rendez-vous de 08:00Z → pas encore l'heure.
		var rdv = rdv(StatutRendezVous.RESERVE);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.marquerAbsent(SECRETAIRE_ID, RDV_ID))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("heure de début")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-07"));

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUneAbsenceExactementAheureDebut() {
		// RG-07 : « après l'heure de début » est strict — à l'heure pile, refus.
		var rdv = rdv(StatutRendezVous.RESERVE, Instant.parse("2027-01-06T07:00:00Z"));
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.marquerAbsent(SECRETAIRE_ID, RDV_ID))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("heure de début")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-07"));

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUneAbsenceDUnAutreJour() {
		// RG-07 : le lendemain de l'horloge, même heure dépassée.
		var rdv = rdv(StatutRendezVous.RESERVE, Instant.parse("2027-01-07T06:00:00Z"));
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

		assertThatThrownBy(() -> service.marquerAbsent(SECRETAIRE_ID, RDV_ID))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("jour du rendez-vous")
				.hasMessageContaining("2027-01-07")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-07"));

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void refuseLesStatutsInterditsPourUneAbsence() {
		// RG-04 : ARRIVE, TERMINE, ANNULE et ABSENT déjà posé ne passent pas à ABSENT.
		for (StatutRendezVous statut : new StatutRendezVous[] { StatutRendezVous.ARRIVE,
				StatutRendezVous.TERMINE, StatutRendezVous.ANNULE, StatutRendezVous.ABSENT }) {
			var rdv = rdv(statut, Instant.parse("2027-01-06T06:00:00Z"));
			given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

			assertThatThrownBy(() -> service.marquerAbsent(SECRETAIRE_ID, RDV_ID))
					.isInstanceOf(ExceptionMetier.class)
					.hasMessageContaining("marqué absent")
					.hasMessageContaining(statut.name())
					.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
							.isEqualTo("RG-04"));

			assertThat(rdv.getStatut()).isEqualTo(statut);
		}
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void unRendezVousReservePasseAConfirmeEtEstHistorise() {
		// SE4 : RESERVE → CONFIRME, seule transition de confirmation (RG-04).
		var rdv = rdv(StatutRendezVous.RESERVE);
		var auteur = secretaire();
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(auteur));

		var reponse = service.changerStatut(SECRETAIRE_ID, RDV_ID, "CONFIRME");

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.CONFIRME);
		assertThat(reponse.statut()).isEqualTo("CONFIRME");
		verify(rendezVous).save(rdv);

		// RG-16 : une seule ligne RESERVE → CONFIRME, auteur = le secrétaire.
		var captur = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(captur.capture());
		assertThat(captur.getValue().getAncienStatut())
				.isEqualTo(StatutRendezVous.RESERVE);
		assertThat(captur.getValue().getNouveauStatut())
				.isEqualTo(StatutRendezVous.CONFIRME);
		assertThat(captur.getValue().getAuteur()).isSameAs(auteur);
	}

	@Test
	void unRendezVousArrivePasseATermine() {
		// SE4 : ARRIVE → TERMINE, même transition que la clôture du médecin (M3).
		var rdv = rdv(StatutRendezVous.ARRIVE);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(secretaire()));

		var reponse = service.changerStatut(SECRETAIRE_ID, RDV_ID, "TERMINE");

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.TERMINE);
		assertThat(reponse.statut()).isEqualTo("TERMINE");
	}

	@Test
	void uneAnnulationParLaSecretaireEstAccepteeMemeAMoinsDeDeuxHeures() {
		// RG-02 : le délai de 2 h ne vise que le patient — début dans 30 min.
		var rdv = rdv(StatutRendezVous.CONFIRME,
				Instant.parse("2027-01-06T07:30:00Z"));
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));
		given(utilisateurs.findById(SECRETAIRE_ID)).willReturn(Optional.of(secretaire()));

		var reponse = service.changerStatut(SECRETAIRE_ID, RDV_ID, "ANNULE");

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.ANNULE);
		assertThat(reponse.statut()).isEqualTo("ANNULE");
		verify(historique).save(any());
	}

	@Test
	void refuseUneTransitionAbsenteDeRg04() {
		// (statut actuel, statut demandé) hors cycle de vie de RG-04.
		record HorsCycle(StatutRendezVous actuel, String demande) {
		}
		for (var cas : List.of(new HorsCycle(StatutRendezVous.RESERVE, "TERMINE"),
				new HorsCycle(StatutRendezVous.CONFIRME, "CONFIRME"),
				new HorsCycle(StatutRendezVous.ARRIVE, "ANNULE"),
				new HorsCycle(StatutRendezVous.ANNULE, "ANNULE"))) {
			var rdv = rdv(cas.actuel());
			given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

			assertThatThrownBy(
					() -> service.changerStatut(SECRETAIRE_ID, RDV_ID, cas.demande()))
					.isInstanceOf(ExceptionMetier.class)
					.hasMessageContaining("Transition interdite : " + cas.actuel() + " → "
							+ cas.demande())
					.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
							.isEqualTo("RG-04"));

			assertThat(rdv.getStatut()).isEqualTo(cas.actuel());
		}
		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void leMessageDeRefusIndiqueLesStatutsAutorises() {
		// Critère SE4 : le refus cite les statuts autorisés depuis l'état actuel.
		var reserve = rdv(StatutRendezVous.RESERVE);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(reserve));

		assertThatThrownBy(() -> service.changerStatut(SECRETAIRE_ID, RDV_ID, "TERMINE"))
				.hasMessageContaining("Depuis RESERVE, les statuts autorisés sont : CONFIRME, "
						+ "ARRIVE, ANNULE, ABSENT");

		// Un état final n'autorise plus rien.
		var termine = rdv(StatutRendezVous.TERMINE);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(termine));

		assertThatThrownBy(() -> service.changerStatut(SECRETAIRE_ID, RDV_ID, "ANNULE"))
				.hasMessageContaining("aucun changement de statut n'est autorisé (état final)");
	}

	@Test
	void refuseArriveEtAbsentQuiOntLeurPropreAction() {
		// RG-07 : ces deux statuts ne passent pas par ce chemin, sinon le
		// contrôle du jour et de l'heure serait contournable.
		for (String demande : List.of("ARRIVE", "ABSENT")) {
			// Le refus a lieu avant le chargement du rendez-vous : rien à stubber.
			var rdv = rdv(StatutRendezVous.RESERVE);

			assertThatThrownBy(() -> service.changerStatut(SECRETAIRE_ID, RDV_ID, demande))
					.isInstanceOf(ExceptionMetier.class)
					.hasMessageContaining("action dédiée")
					.hasMessageContaining("RG-07")
					.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
							.isNull());

			assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		}
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUnStatutInconnu() {
		// Refus avant le chargement du rendez-vous : rien à stubber.
		var rdv = rdv(StatutRendezVous.RESERVE);

		assertThatThrownBy(() -> service.changerStatut(SECRETAIRE_ID, RDV_ID, "EN_COURS"))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("Statut invalide : utilisez CONFIRME, TERMINE ou ANNULE")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle()).isNull());

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.RESERVE);
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUnRendezVousInconnu() {
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.marquerArrive(SECRETAIRE_ID, RDV_ID))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");

		verify(historique, never()).save(any());
	}
}
