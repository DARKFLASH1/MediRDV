package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.SpecialiteRequest;
import com.medirdv.entity.Specialite;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.SpecialiteRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Règles du catalogue de spécialités (A3) : RG-11 pour l'unicité du nom et
 * l'interdiction de supprimer une spécialité rattachée à un médecin.
 */
@ExtendWith(MockitoExtension.class)
class SpecialiteServiceTest {

	@Mock
	private SpecialiteRepository specialites;

	private SpecialiteService service;

	@BeforeEach
	void initialiser() {
		service = new SpecialiteService(specialites);
	}

	private static Specialite specialite(Long id, String nom) {
		var s = new Specialite(nom);
		// L'identifiant est généré par la base : on le fixe pour le test.
		org.springframework.test.util.ReflectionTestUtils.setField(s, "id", id);
		return s;
	}

	@Test
	void creationAjouteLaSpecialite() {
		given(specialites.existeAvecNomInsensibleACasse("Cardiologie")).willReturn(false);
		given(specialites.save(any(Specialite.class))).willAnswer(invocation -> {
			// save() reçoit l'entité : on lui donne l'id que la base aurait donné.
			var enregistree = invocation.getArgument(0, Specialite.class);
			org.springframework.test.util.ReflectionTestUtils.setField(enregistree, "id", 1L);
			return enregistree;
		});

		var reponse = service.creer(new SpecialiteRequest("Cardiologie"));

		ArgumentCaptor<Specialite> capteur = ArgumentCaptor.forClass(Specialite.class);
		verify(specialites).save(capteur.capture());
		assertThat(reponse.nom()).isEqualTo("Cardiologie");
		assertThat(capteur.getValue().getNom()).isEqualTo("Cardiologie");
	}

	@Test
	void nomDejaUtiliseQuelleQueSoitLaCasseEstRefuse() {
		given(specialites.existeAvecNomInsensibleACasse("cardiologie")).willReturn(true);

		assertThatThrownBy(() -> service.creer(new SpecialiteRequest("cardiologie")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("existe déjà")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-11"));

		// Refus avant toute écriture.
		verify(specialites, never()).save(any());
	}

	@Test
	void renommerVersUnNomExistantEstRefuse() {
		given(specialites.findById(1L)).willReturn(Optional.of(specialite(1L, "Cardiologie")));
		given(specialites.existeAvecNomInsensibleACasseSauf("Dermatologie", 1L)).willReturn(true);

		assertThatThrownBy(() -> service.renommer(1L, new SpecialiteRequest("Dermatologie")))
				.isInstanceOf(ExceptionMetier.class)
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-11"));

		// La spécialité existante n'est pas modifiée.
		verify(specialites, never()).save(any());
	}

	@Test
	void renommerVersSonPropriNomNestPasUnDoublon() {
		given(specialites.findById(1L)).willReturn(Optional.of(specialite(1L, "Cardiologie")));
		// Le contrôle exclut la spécialité elle-même : pas de doublon signalé.
		given(specialites.existeAvecNomInsensibleACasseSauf("Cardiologie", 1L)).willReturn(false);

		var reponse = service.renommer(1L, new SpecialiteRequest("Cardiologie"));

		assertThat(reponse.nom()).isEqualTo("Cardiologie");
		// L'entité est gérée par la transaction : le changement part en base
		// sans appel explicite à save().
		verify(specialites, never()).save(any());
	}

	@Test
	void suppressionDuneSpecialiteLibreEstAutorisee() {
		given(specialites.findById(1L)).willReturn(Optional.of(specialite(1L, "Cardiologie")));
		given(specialites.compterMedecins(1L)).willReturn(0L);

		service.supprimer(1L);

		verify(specialites).delete(any(Specialite.class));
	}

	@Test
	void suppressionDuneSpecialiteRattacheeEstRefuseeAvecLeNombreDeMedecins() {
		given(specialites.findById(1L)).willReturn(Optional.of(specialite(1L, "Cardiologie")));
		given(specialites.compterMedecins(1L)).willReturn(3L);

		assertThatThrownBy(() -> service.supprimer(1L))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("3 médecin")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-11"));

		// Aucune suppression tentée.
		verify(specialites, never()).delete(any());
	}

	@Test
	void identifiantInconnuRenvoie404() {
		given(specialites.findById(anyLong())).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.supprimer(99L))
				.isInstanceOf(RessourceIntrouvable.class);
	}
}
