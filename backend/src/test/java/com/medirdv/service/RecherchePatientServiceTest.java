package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.medirdv.entity.Patient;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.PatientRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Recherche de patient par le secrétariat (SE5, sprint S5) : terme rogné et
 * transmis au repository avec une borne de résultats, terme trop court refusé,
 * et réponse limitée aux données de contact (RG-12).
 */
@ExtendWith(MockitoExtension.class)
class RecherchePatientServiceTest {

	@Mock
	private PatientRepository patients;

	private RecherchePatientService service;

	@BeforeEach
	void initialiser() {
		service = new RecherchePatientService(patients);
	}

	private static Patient patient(long id, String nom, String prenom, String email) {
		var compte = new Utilisateur(email, "$2a$hash", nom, prenom, RoleUtilisateur.PATIENT,
				true, false);
		ReflectionTestUtils.setField(compte, "id", id);
		var p = new Patient(compte, "0600000000");
		ReflectionTestUtils.setField(p, "utilisateurId", id);
		return p;
	}

	@Test
	void leTermeEstRogneEtBornéAvantDAetreTransmis() {
		// Le terme n'est que rogné : la casse est neutralisée par lower()
		// dans la requête.
		given(patients.rechercher(eq("Martin"), any(Pageable.class)))
				.willReturn(List.of(patient(5L, "Martin", "Claire", "claire@example.fr")));

		var reponse = service.rechercher("  Martin  ");

		assertThat(reponse).hasSize(1);
		assertThat(reponse.get(0).id()).isEqualTo(5L);
		assertThat(reponse.get(0).nom()).isEqualTo("Martin");
		assertThat(reponse.get(0).prenom()).isEqualTo("Claire");
		assertThat(reponse.get(0).email()).isEqualTo("claire@example.fr");
		assertThat(reponse.get(0).telephone()).isEqualTo("0600000000");

		// Borne de 20 résultats (Pageable.ofSize).
		var captur = ArgumentCaptor.forClass(Pageable.class);
		verify(patients).rechercher(eq("Martin"), captur.capture());
		assertThat(captur.getValue().getPageSize()).isEqualTo(20);
	}

	@Test
	void aucunPatientNeCorrespondRenvoieUneListeVide() {
		given(patients.rechercher(eq("inexistant"), any(Pageable.class)))
				.willReturn(List.of());

		// Point ouvert 3 : un patient sans compte n'est pas en base.
		assertThat(service.rechercher("inexistant")).isEmpty();
	}

	@Test
	void unTermeTropCourtEstRefuse() {
		for (String terme : new String[] { null, "", " ", "a" }) {
			assertThatThrownBy(() -> service.rechercher(terme))
					.isInstanceOf(ExceptionMetier.class)
					.hasMessageContaining("au moins 2 caractères")
					.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle()).isNull());
		}
		verifyNoInteractions(patients);
	}

	@Test
	void leTermePeutEtreUnEmail() {
		given(patients.rechercher(eq("claire@example.fr"), any(Pageable.class)))
				.willReturn(List.of(patient(5L, "Martin", "Claire", "claire@example.fr")));

		assertThat(service.rechercher("claire@example.fr")).hasSize(1);
	}
}
