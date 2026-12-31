package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Clôture d'une consultation (M3) : ARRIVE → TERMINE uniquement (RG-04),
 * historisation avec le médecin comme auteur (RG-16) et cloisonnement entre
 * médecins (RG-12).
 */
@ExtendWith(MockitoExtension.class)
class ClotureConsultationServiceTest {

	private static final long MEDECIN_ID = 10L;
	private static final long AUTRE_MEDECIN_ID = 11L;
	private static final long RDV_ID = 42L;

	@Mock
	private RendezVousRepository rendezVous;

	@Mock
	private HistoriqueStatutRepository historique;

	private ClotureConsultationService service;

	@BeforeEach
	void initialiser() {
		service = new ClotureConsultationService(rendezVous, historique);
	}

	/** Rendez-vous appartenant à {@code medecinId} au statut donné. */
	private RendezVous rdv(long medecinId, StatutRendezVous statut) {
		var compteMedecin = new Utilisateur("karim@example.fr", "$2a$hash", "Benali", "Karim",
				RoleUtilisateur.MEDECIN, true, false);
		ReflectionTestUtils.setField(compteMedecin, "id", medecinId);
		var medecin = new Medecin(compteMedecin, new Specialite("Cardiologie"), 30);
		ReflectionTestUtils.setField(medecin, "id", medecinId);
		var comptePatient = new Utilisateur("claire@example.fr", "$2a$hash", "Martin", "Claire",
				RoleUtilisateur.PATIENT, true, false);
		ReflectionTestUtils.setField(comptePatient, "id", 5L);
		var patient = new Patient(comptePatient, "0600000000");
		ReflectionTestUtils.setField(patient, "utilisateurId", 5L);
		var rdv = new RendezVous(medecin, patient, Instant.parse("2027-01-06T09:00:00Z"),
				Instant.parse("2027-01-06T09:30:00Z"), "Contrôle", statut);
		ReflectionTestUtils.setField(rdv, "id", RDV_ID);
		return rdv;
	}

	@Test
	void unRendezVousArrivePasseATermineEtEstHistorise() {
		var rdv = rdv(MEDECIN_ID, StatutRendezVous.ARRIVE);
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

		var reponse = service.terminer(MEDECIN_ID, RDV_ID);

		assertThat(rdv.getStatut()).isEqualTo(StatutRendezVous.TERMINE);
		assertThat(reponse.id()).isEqualTo(RDV_ID);
		assertThat(reponse.statut()).isEqualTo("TERMINE");
		verify(rendezVous).save(rdv);

		// RG-16 : une seule ligne ARRIVE → TERMINE, auteur = le médecin.
		var captur = ArgumentCaptor.forClass(HistoriqueStatut.class);
		verify(historique).save(captur.capture());
		var ligne = captur.getValue();
		assertThat(ligne.getRendezVous()).isSameAs(rdv);
		assertThat(ligne.getAncienStatut()).isEqualTo(StatutRendezVous.ARRIVE);
		assertThat(ligne.getNouveauStatut()).isEqualTo(StatutRendezVous.TERMINE);
		assertThat(ligne.getAuteur()).isSameAs(rdv.getMedecin().getUtilisateur());
	}

	@Test
	void refuseUnRendezVousQuiNestPasArrive() {
		// RG-04 : RESERVE, CONFIRME, ANNULE, ABSENT et TERMINE sont refusés.
		for (StatutRendezVous statut : new StatutRendezVous[] { StatutRendezVous.RESERVE,
				StatutRendezVous.CONFIRME, StatutRendezVous.ANNULE, StatutRendezVous.ABSENT,
				StatutRendezVous.TERMINE }) {
			var rdv = rdv(MEDECIN_ID, statut);
			given(rendezVous.findById(RDV_ID)).willReturn(Optional.of(rdv));

			assertThatThrownBy(() -> service.terminer(MEDECIN_ID, RDV_ID))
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
	void refuseLeRendezVousDunAutreMedecin() {
		// RG-12 : traité comme introuvable, sans révéler son existence.
		given(rendezVous.findById(RDV_ID))
				.willReturn(Optional.of(rdv(AUTRE_MEDECIN_ID, StatutRendezVous.ARRIVE)));

		assertThatThrownBy(() -> service.terminer(MEDECIN_ID, RDV_ID))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");

		verify(rendezVous, never()).save(any());
		verify(historique, never()).save(any());
	}

	@Test
	void refuseUnRendezVousInconnu() {
		given(rendezVous.findById(RDV_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.terminer(MEDECIN_ID, RDV_ID))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Rendez-vous introuvable");
	}
}
