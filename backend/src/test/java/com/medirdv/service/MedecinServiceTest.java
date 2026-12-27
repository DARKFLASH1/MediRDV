package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.CreerMedecinRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.SpecialiteRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Règles de création d'un compte médecin (A1) : RG-10 pour l'email, spécialité
 * obligatoire du catalogue (A3), durée 30 min par défaut, RG-19/RG-20 pour le
 * mot de passe temporaire.
 */
@ExtendWith(MockitoExtension.class)
class MedecinServiceTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	@Mock
	private SpecialiteRepository specialites;

	@Mock
	private MedecinRepository medecins;

	/** Vrai BCrypt : on peut alors vérifier que le hash correspond bien au clair. */
	private final PasswordEncoder encodeurMotsDePasse = new BCryptPasswordEncoder();

	private MedecinService service;

	@BeforeEach
	void initialiser() {
		service = new MedecinService(utilisateurs, specialites, medecins, encodeurMotsDePasse,
				new GenerateurMotDePasseTemporaire());
	}

	private static final CreerMedecinRequest DEMANDE =
			new CreerMedecinRequest("Martin", "Claire", "claire@example.fr", 7L, null);

	private static Specialite specialite() {
		return new Specialite("Cardiologie");
	}

	@Test
	void creationProduitUnMedecinActifAvecMotDePasseTemporaire() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("claire@example.fr")).willReturn(false);
		given(specialites.findById(7L)).willReturn(Optional.of(specialite()));

		var reponse = service.creer(DEMANDE);

		ArgumentCaptor<com.medirdv.entity.Utilisateur> capteur =
				ArgumentCaptor.forClass(com.medirdv.entity.Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		var enregistre = capteur.getValue();

		// Rôle et statut attendus par A1 et RG-12.
		assertThat(enregistre.getRole()).isEqualTo(RoleUtilisateur.MEDECIN);
		assertThat(enregistre.isActif()).isTrue();
		// RG-19 : à changer à la première connexion.
		assertThat(enregistre.isMotDePasseTemporaire()).isTrue();

		// La réponse contient le clair, la base seulement le hash (RG-20).
		assertThat(reponse.motDePasseTemporaire()).hasSizeGreaterThanOrEqualTo(8);
		assertThat(enregistre.getMotDePasseHash()).startsWith("$2");
		assertThat(encodeurMotsDePasse.matches(reponse.motDePasseTemporaire(),
				enregistre.getMotDePasseHash())).isTrue();

		assertThat(reponse.role()).isEqualTo("MEDECIN");
		assertThat(reponse.email()).isEqualTo("claire@example.fr");
	}

	@Test
	void laDureeParDefautEstTrenteMinutes() {
		given(utilisateurs.existeAvecEmailInsensibleACasse(any())).willReturn(false);
		given(specialites.findById(7L)).willReturn(Optional.of(specialite()));

		// A1 : durée absente du formulaire = 30 minutes (décision 6.1-3).
		service.creer(DEMANDE);

		ArgumentCaptor<com.medirdv.entity.Medecin> capteur =
				ArgumentCaptor.forClass(com.medirdv.entity.Medecin.class);
		verify(medecins).save(capteur.capture());
		assertThat(capteur.getValue().getDureeConsultationMinutes()).isEqualTo(30);
		assertThat(capteur.getValue().getSpecialite().getNom()).isEqualTo("Cardiologie");
	}

	@Test
	void laDureeSaisieRemplaceLeDefaut() {
		given(utilisateurs.existeAvecEmailInsensibleACasse(any())).willReturn(false);
		given(specialites.findById(7L)).willReturn(Optional.of(specialite()));

		service.creer(new CreerMedecinRequest("Martin", "Claire", "claire@example.fr", 7L, 45));

		ArgumentCaptor<com.medirdv.entity.Medecin> capteur =
				ArgumentCaptor.forClass(com.medirdv.entity.Medecin.class);
		verify(medecins).save(capteur.capture());
		assertThat(capteur.getValue().getDureeConsultationMinutes()).isEqualTo(45);
	}

	@Test
	void emailDejaUtiliseEstRefuseAvecLaRegleRg10() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("claire@example.fr")).willReturn(true);

		assertThatThrownBy(() -> service.creer(DEMANDE))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("email")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-10"));

		// Refus avant toute écriture.
		verify(utilisateurs, never()).save(any());
		verify(medecins, never()).save(any());
	}

	@Test
	void specialiteInconnueEstRefuseeAvantTouteEcriture() {
		given(utilisateurs.existeAvecEmailInsensibleACasse(any())).willReturn(false);
		given(specialites.findById(999L)).willReturn(Optional.empty());

		var demande = new CreerMedecinRequest("Martin", "Claire", "claire@example.fr", 999L, null);

		assertThatThrownBy(() -> service.creer(demande))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("Spécialité inconnue");

		// Aucun compte créé pour une spécialité inexistante (critère A1).
		verify(utilisateurs, never()).save(any());
		verify(medecins, never()).save(any());
	}
}
