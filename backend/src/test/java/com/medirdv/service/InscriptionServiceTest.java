package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.InscriptionRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.PatientRepository;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Règles métier de l'inscription (P1) : RG-10 pour l'email, RG-20 étant
 * couvert par la validation du DTO et testé côté contrôleur.
 */
@ExtendWith(MockitoExtension.class)
class InscriptionServiceTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	@Mock
	private PatientRepository patients;

	@Mock
	private PasswordEncoder encodeurMotsDePasse;

	@Mock
	private JwtService jwtService;

	@InjectMocks
	private InscriptionService service;

	private static final InscriptionRequest DEMANDE = new InscriptionRequest(
			"Dupont", "Marie", "06 12 34 56 78", "marie@example.fr", "motdepasse123");

	@Test
	void inscriptionCreeUnPatientActifEtRenvoieUnJeton() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("marie@example.fr")).willReturn(false);
		given(encodeurMotsDePasse.encode("motdepasse123")).willReturn("$2a$hash");
		given(jwtService.generer(any())).willReturn("jeton-signé");
		given(jwtService.getDureeValiditeSecondes()).willReturn(1800L);

		var reponse = service.inscrire(DEMANDE);

		assertThat(reponse.token()).isEqualTo("jeton-signé");
		assertThat(reponse.type()).isEqualTo("Bearer");
		assertThat(reponse.role()).isEqualTo("PATIENT");
		assertThat(reponse.expireDansSecondes()).isEqualTo(1800L);

		// L'utilisateur est enregistré avec le hash, jamais le mot de passe en clair.
		ArgumentCaptor<com.medirdv.entity.Utilisateur> capteur =
				ArgumentCaptor.forClass(com.medirdv.entity.Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		var enregistre = capteur.getValue();
		assertThat(enregistre.getMotDePasseHash()).isEqualTo("$2a$hash");
		assertThat(enregistre.getRole()).isEqualTo(RoleUtilisateur.PATIENT);
		assertThat(enregistre.isActif()).isTrue();
		assertThat(enregistre.getEmail()).isEqualTo("marie@example.fr");

		// La ligne patient porte bien le téléphone du formulaire (P1).
		ArgumentCaptor<com.medirdv.entity.Patient> capteurPatient =
				ArgumentCaptor.forClass(com.medirdv.entity.Patient.class);
		verify(patients).save(capteurPatient.capture());
		assertThat(capteurPatient.getValue().getTelephone()).isEqualTo("06 12 34 56 78");
	}

	@Test
	void emailDejaUtiliseEstRefuseAvecLaRegleRg10() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("marie@example.fr")).willReturn(true);

		assertThatThrownBy(() -> service.inscrire(DEMANDE))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("email")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle()).isEqualTo("RG-10"));

		// Refus avant toute écriture : rien n'est enregistré.
		verify(utilisateurs, never()).save(any());
		verify(patients, never()).save(any());
	}
}
