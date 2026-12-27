package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.DisponibiliteRequest;
import com.medirdv.dto.DisponibiliteResponse;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.MedecinRepository;
import java.time.LocalTime;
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
 * Règles des disponibilités hebdomadaires (M1) : RG-08 (fin après début,
 * durée ≥ consultation, pas de chevauchement le même jour), RG-12 (on ne
 * touche que ses propres plages) et RG-09 (la suppression ne touche que la
 * plage — aucun rendez-vous n'est appelé).
 */
@ExtendWith(MockitoExtension.class)
class DisponibiliteServiceTest {

	@Mock
	private DisponibiliteRepository disponibilites;

	@Mock
	private MedecinRepository medecins;

	private DisponibiliteService service;

	@BeforeEach
	void initialiser() {
		service = new DisponibiliteService(disponibilites, medecins);
	}

	/** Médecin de test (id fixe : entité non persistée), 30 min par défaut. */
	private static Medecin medecin(long id, int dureeConsultation) {
		var compte = new Utilisateur("claire@example.fr", "$2a$hash", "Martin", "Claire",
				RoleUtilisateur.MEDECIN, true, false);
		var medecin = new Medecin(compte, new Specialite("Cardiologie"), dureeConsultation);
		ReflectionTestUtils.setField(medecin, "id", id);
		return medecin;
	}

	/** Plage existante appartenant au médecin donné. */
	private static Disponibilite dispo(long id, Medecin proprietaire, int jour, String debut,
			String fin) {
		var disponibilite = new Disponibilite(proprietaire, jour, LocalTime.parse(debut),
				LocalTime.parse(fin));
		ReflectionTestUtils.setField(disponibilite, "id", id);
		return disponibilite;
	}

	private static DisponibiliteRequest demande(int jour, String debut, String fin) {
		return new DisponibiliteRequest(jour, debut, fin);
	}

	@Test
	void ajouteUnePlageValide() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.chevauche(anyLong(), org.mockito.ArgumentMatchers.anyInt(),
				any(LocalTime.class), any(LocalTime.class))).willReturn(false);
		given(disponibilites.save(any(Disponibilite.class))).willAnswer(invocation -> {
			var enregistree = invocation.getArgument(0, Disponibilite.class);
			ReflectionTestUtils.setField(enregistree, "id", 10L);
			return enregistree;
		});

		var reponse = service.ajouter(1L, demande(1, "09:00", "10:30"));

		ArgumentCaptor<Disponibilite> capteur = ArgumentCaptor.forClass(Disponibilite.class);
		verify(disponibilites).save(capteur.capture());
		assertThat(reponse.id()).isEqualTo(10L);
		assertThat(reponse.jourSemaine()).isEqualTo(1);
		assertThat(reponse.heureDebut()).isEqualTo("09:00");
		assertThat(reponse.heureFin()).isEqualTo("10:30");
		assertThat(capteur.getValue().getMedecin().getId()).isEqualTo(1L);
	}

	@Test
	void finEgaleAuDebutEstRefusee() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));

		// RG-08 : « fin strictement postérieure à début » — égalité comprise.
		assertThatThrownBy(() -> service.ajouter(1L, demande(1, "09:00", "09:00")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("strictement postérieure")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-08"));

		verify(disponibilites, never()).save(any());
	}

	@Test
	void finAnterieureAuDebutEstRefusee() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));

		assertThatThrownBy(() -> service.ajouter(1L, demande(1, "14:00", "10:00")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-08"));

		// Refus avant toute écriture — et avant même le contrôle de chevauchement.
		verify(disponibilites, never()).save(any());
		verify(disponibilites, never()).chevauche(anyLong(), org.mockito.ArgumentMatchers.anyInt(),
				any(), any());
	}

	@Test
	void plagePlusCourteQuUneConsultationEstRefusee() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));

		// 20 minutes pour 30 minutes de consultation (RG-08).
		assertThatThrownBy(() -> service.ajouter(1L, demande(1, "09:00", "09:20")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("30 minutes")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-08"));

		verify(disponibilites, never()).save(any());
	}

	@Test
	void plageDExactementUneConsultationEstAcceptee() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.chevauche(anyLong(), org.mockito.ArgumentMatchers.anyInt(),
				any(LocalTime.class), any(LocalTime.class))).willReturn(false);
		given(disponibilites.save(any(Disponibilite.class))).willAnswer(invocation ->
				invocation.getArgument(0, Disponibilite.class));

		// Frontière de RG-08 : la durée est au moins égale à une consultation.
		var reponse = service.ajouter(1L, demande(3, "14:00", "14:30"));

		assertThat(reponse.heureFin()).isEqualTo("14:30");
		verify(disponibilites).save(any(Disponibilite.class));
	}

	@Test
	void chevauchementLeMemeJourEstRefuse() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.chevauche(1L, 1, LocalTime.parse("10:00"),
				LocalTime.parse("11:00"))).willReturn(true);

		// 10:00 chevauche la plage 09:00–10:30 du même jour (RG-08).
		assertThatThrownBy(() -> service.ajouter(1L, demande(1, "10:00", "11:00")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("chevauche")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-08"));

		verify(disponibilites, never()).save(any());
	}

	@Test
	void modificationExclutLaPlageEnCoursDuControle() {
		var existante = dispo(10L, medecin(1L, 30), 1, "09:00", "10:00");
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findById(10L)).willReturn(Optional.of(existante));
		// La plage modifiée s'exclut elle-même : se réenregistrer n'est pas un
		// chevauchement (RG-08)…
		given(disponibilites.chevaucheSauf(1L, 1, LocalTime.parse("09:00"),
				LocalTime.parse("10:00"), 10L)).willReturn(false);

		var reponse = service.modifier(1L, 10L, demande(1, "09:00", "10:00"));

		assertThat(reponse.id()).isEqualTo(10L);
		assertThat(existante.getHeureFin()).isEqualTo(LocalTime.parse("10:00"));
		// L'entité est gérée par la transaction : pas de save() explicite.
		verify(disponibilites, never()).save(any());
	}

	@Test
	void modificationChevauchanteEstRefusee() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findById(10L))
				.willReturn(Optional.of(dispo(10L, medecin(1L, 30), 1, "09:00", "10:00")));
		given(disponibilites.chevaucheSauf(anyLong(), org.mockito.ArgumentMatchers.anyInt(),
				any(LocalTime.class), any(LocalTime.class), anyLong())).willReturn(true);

		assertThatThrownBy(() -> service.modifier(1L, 10L, demande(1, "09:30", "11:00")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-08"));
	}

	@Test
	void modificationDunePlageDunAutreMedecinEstIntrouvable() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		// RG-12 : la plage existe, mais elle appartient au médecin 2 — pour le
		// médecin 1 elle est « introuvable », aucune fuite d'information.
		given(disponibilites.findById(10L))
				.willReturn(Optional.of(dispo(10L, medecin(2L, 30), 1, "09:00", "10:00")));

		assertThatThrownBy(() -> service.modifier(1L, 10L, demande(1, "09:00", "12:00")))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("introuvable");

		// Aucun contrôle de chevauchement, aucune écriture.
		verify(disponibilites, never()).chevaucheSauf(anyLong(),
				org.mockito.ArgumentMatchers.anyInt(), any(), any(), anyLong());
	}

	@Test
	void suppressionNeToucheQueLaPlage() {
		// RG-09 : l'unique interaction est la suppression de la plage — aucun
		// appel ne pourrait toucher un rendez-vous (le service n'en connaît pas).
		given(disponibilites.findById(10L))
				.willReturn(Optional.of(dispo(10L, medecin(1L, 30), 1, "09:00", "10:00")));

		service.supprimer(1L, 10L);

		verify(disponibilites).delete(any(Disponibilite.class));
		verify(disponibilites, never()).save(any());
	}

	@Test
	void suppressionDunePlageInconnueRenvoie404() {
		given(disponibilites.findById(anyLong())).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.supprimer(1L, 999L))
				.isInstanceOf(RessourceIntrouvable.class);
	}

	@Test
	void listerFormateLesHeuresAuFormatApi() {
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(10L, medecin(1L, 30), 2, "08:30", "12:00")));

		var liste = service.lister(1L);

		assertThat(liste).containsExactly(new DisponibiliteResponse(10L, 2, "08:30", "12:00"));
	}
}
