package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.UtilisateurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Règles de création de compte par un admin (A2) : RG-10 pour l'email,
 * RG-19 pour le mot de passe temporaire, RG-20 pour sa longueur.
 */
@ExtendWith(MockitoExtension.class)
class CompteAdminServiceTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	/** Vrai BCrypt : on peut alors vérifier que le hash correspond bien au clair. */
	private final PasswordEncoder encodeurMotsDePasse = new BCryptPasswordEncoder();

	/** Construit après l'injection des mocks (@BeforeEach), pas en initialisation de champ. */
	private CompteAdminService service;

	@BeforeEach
	void initialiser() {
		service = new CompteAdminService(utilisateurs, encodeurMotsDePasse,
				new GenerateurMotDePasseTemporaire());
	}

	private static final CreerSecretaireRequest DEMANDE =
			new CreerSecretaireRequest("Martin", "Claire", "claire@example.fr");

	@Test
	void creationProduitUnSecretaireActifAvecMotDePasseTemporaire() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("claire@example.fr")).willReturn(false);

		var reponse = service.creerSecretaire(DEMANDE);

		ArgumentCaptor<com.medirdv.entity.Utilisateur> capteur =
				ArgumentCaptor.forClass(com.medirdv.entity.Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		var enregistre = capteur.getValue();

		// Rôle et statut attendus par A2 et RG-12.
		assertThat(enregistre.getRole()).isEqualTo(RoleUtilisateur.SECRETAIRE);
		assertThat(enregistre.isActif()).isTrue();
		// RG-19 : marqué comme devant être changé à la première connexion.
		assertThat(enregistre.isMotDePasseTemporaire()).isTrue();

		// La réponse contient le clair, la base seulement le hash (RG-20).
		assertThat(reponse.motDePasseTemporaire()).isNotNull();
		assertThat(reponse.motDePasseTemporaire().length()).isGreaterThanOrEqualTo(8);
		assertThat(enregistre.getMotDePasseHash()).startsWith("$2");
		assertThat(enregistre.getMotDePasseHash()).isNotEqualTo(reponse.motDePasseTemporaire());
		assertThat(encodeurMotsDePasse.matches(reponse.motDePasseTemporaire(),
				enregistre.getMotDePasseHash())).isTrue();

		// Métadonnées renvoyées à l'admin pour l'affichage.
		assertThat(reponse.role()).isEqualTo("SECRETAIRE");
		assertThat(reponse.email()).isEqualTo("claire@example.fr");
		assertThat(reponse.nom()).isEqualTo("Martin");
		assertThat(reponse.prenom()).isEqualTo("Claire");
	}

	@Test
	void emailDejaUtiliseEstRefuseAvecLaRegleRg10() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("claire@example.fr")).willReturn(true);

		assertThatThrownBy(() -> service.creerSecretaire(DEMANDE))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("email")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-10"));

		// Refus avant toute écriture.
		verify(utilisateurs, never()).save(any());
	}

	@Test
	void chaqueCreationRecupereUnMotDePasseDifferent() {
		given(utilisateurs.existeAvecEmailInsensibleACasse(any())).willReturn(false);

		var premier = service.creerSecretaire(DEMANDE);
		var second = service.creerSecretaire(DEMANDE);

		// Deux clés de secours identiques seraient un défaut de génération.
		assertThat(premier.motDePasseTemporaire()).isNotEqualTo(second.motDePasseTemporaire());
	}

	@Test
	void leMotDePasseTemporaireRespecteLaRegleRg20SurPlusieursGenerations() {
		given(utilisateurs.existeAvecEmailInsensibleACasse(any())).willReturn(false);

		for (int i = 0; i < 50; i++) {
			var reponse = service.creerSecretaire(DEMANDE);
			// RG-20 : jamais moins de 8 caractères.
			assertThat(reponse.motDePasseTemporaire()).hasSizeGreaterThanOrEqualTo(8);
		}
	}
}
