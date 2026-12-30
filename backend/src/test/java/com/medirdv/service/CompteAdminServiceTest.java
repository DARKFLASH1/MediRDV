package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Règles de création de compte par un admin (A2) : RG-10 pour l'email,
 * RG-19 pour le mot de passe temporaire, RG-20 pour sa longueur — et
 * d'activation/désactivation (A4) : RG-17, refus du propre compte et refus
 * d'un médecin ayant des rendez-vous à venir.
 */
@ExtendWith(MockitoExtension.class)
class CompteAdminServiceTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	@Mock
	private RendezVousActifs rendezVousActifs;

	/** Vrai BCrypt : on peut alors vérifier que le hash correspond bien au clair. */
	private final PasswordEncoder encodeurMotsDePasse = new BCryptPasswordEncoder();

	/** Construit après l'injection des mocks (@BeforeEach), pas en initialisation de champ. */
	private CompteAdminService service;

	@BeforeEach
	void initialiser() {
		// Horizon 8 semaines (ADR 0005), horloge figée : la fenêtre des
		// rendez-vous consultée est déterministe.
		service = new CompteAdminService(utilisateurs, encodeurMotsDePasse,
				new GenerateurMotDePasseTemporaire(), rendezVousActifs,
				new ReservationProperties(56, 2),
				Clock.fixed(Instant.parse("2027-01-04T07:00:00Z"), ZoneId.of("Europe/Paris")));
	}

	private static final CreerSecretaireRequest DEMANDE =
			new CreerSecretaireRequest("Martin", "Claire", "claire@example.fr");

	/** Compte de test avec l'identifiant posé (l'entité n'est pas persistée). */
	private static Utilisateur compte(long id, RoleUtilisateur role, boolean actif) {
		var compte = new Utilisateur("compte" + id + "@example.fr", "$2a$hash", "Nom", "Prenom",
				role, actif, false);
		ReflectionTestUtils.setField(compte, "id", id);
		return compte;
	}

	@Test
	void creationProduitUnSecretaireActifAvecMotDePasseTemporaire() {
		given(utilisateurs.existeAvecEmailInsensibleACasse("claire@example.fr")).willReturn(false);

		var reponse = service.creerSecretaire(DEMANDE);

		ArgumentCaptor<Utilisateur> capteur = ArgumentCaptor.forClass(Utilisateur.class);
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

	// --- A4 : activation / désactivation (RG-17) ---

	@Test
	void desactivationRetireLAccesSansSupprimerLeCompte() {
		given(utilisateurs.findById(7L)).willReturn(Optional.of(compte(7L,
				RoleUtilisateur.SECRETAIRE, true)));

		// L'admin (id=1) vise le secrétaire (id=7).
		var reponse = service.changerActivation(7L, false, 1L);

		ArgumentCaptor<Utilisateur> capteur = ArgumentCaptor.forClass(Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());

		// RG-17 : la ligne existe toujours (l'historique reste), seule
		// l'activation change.
		assertThat(capteur.getValue().isActif()).isFalse();
		assertThat(reponse.actif()).isFalse();
		assertThat(reponse.role()).isEqualTo("SECRETAIRE");
	}

	@Test
	void reactivationRedonneLaConnexion() {
		given(utilisateurs.findById(7L)).willReturn(Optional.of(compte(7L,
				RoleUtilisateur.SECRETAIRE, false)));

		var reponse = service.changerActivation(7L, true, 1L);

		ArgumentCaptor<Utilisateur> capteur = ArgumentCaptor.forClass(Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		assertThat(capteur.getValue().isActif()).isTrue();
		assertThat(reponse.actif()).isTrue();
		// Réactiver ne consulte jamais les rendez-vous : le refus ne vise
		// que la désactivation d'un médecin.
		verifyNoInteractions(rendezVousActifs);
	}

	@Test
	void onNePeutPasDesactiverSonPropreCompte() {
		given(utilisateurs.findById(1L)).willReturn(Optional.of(compte(1L,
				RoleUtilisateur.ADMIN, true)));

		assertThatThrownBy(() -> service.changerActivation(1L, false, 1L))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("propre compte")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-17"));

		// Refus avant toute écriture.
		verify(utilisateurs, never()).save(any());
	}

	@Test
	void unMedecinAvecRendezVousAVenirEstRefuseAvecLeNombre() {
		given(utilisateurs.findById(9L)).willReturn(Optional.of(compte(9L,
				RoleUtilisateur.MEDECIN, true)));
		// Deux rendez-vous actifs dans la fenêtre consultée (RG-17).
		given(rendezVousActifs.parMedecin(eq(9L), any(Instant.class), any(Instant.class)))
				.willReturn(List.of(new Periode(Instant.parse("2027-01-05T08:00:00Z"),
						Instant.parse("2027-01-05T08:30:00Z")),
						new Periode(Instant.parse("2027-01-12T08:00:00Z"),
								Instant.parse("2027-01-12T08:30:00Z"))));

		assertThatThrownBy(() -> service.changerActivation(9L, false, 1L))
				.isInstanceOf(ExceptionMetier.class)
				// Le nombre de rendez-vous concernés doit être indiqué.
				.hasMessageContaining("2 rendez-vous")
				.satisfies(e -> assertThat(((ExceptionMetier) e).getCodeRegle())
						.isEqualTo("RG-17"));

		verify(utilisateurs, never()).save(any());
		// La fenêtre part de maintenant jusqu'à l'horizon de réservation
		// (8 semaines, ADR 0005) : elle couvre tout rendez-vous existant.
		verify(rendezVousActifs).parMedecin(eq(9L),
				eq(Instant.parse("2027-01-04T07:00:00Z")),
				eq(Instant.parse("2027-01-04T07:00:00Z").plusSeconds(56L * 24 * 3600)));
	}

	@Test
	void unMedecinSansRendezVousEstDesactive() {
		given(utilisateurs.findById(9L)).willReturn(Optional.of(compte(9L,
				RoleUtilisateur.MEDECIN, true)));
		given(rendezVousActifs.parMedecin(anyLong(), any(Instant.class), any(Instant.class)))
				.willReturn(List.of());

		var reponse = service.changerActivation(9L, false, 1L);

		assertThat(reponse.actif()).isFalse();
	}

	@Test
	void unSecretaireEstDesactiveSansConsulterLesRendezVous() {
		given(utilisateurs.findById(7L)).willReturn(Optional.of(compte(7L,
				RoleUtilisateur.SECRETAIRE, true)));

		service.changerActivation(7L, false, 1L);

		// Seul un médecin a des rendez-vous à protéger (RG-17).
		verifyNoInteractions(rendezVousActifs);
	}

	@Test
	void unCompteInconnuEstIntrouvable() {
		given(utilisateurs.findById(999L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.changerActivation(999L, false, 1L))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Compte introuvable");
	}

	@Test
	void laListeDesComptesExposeLesEtats() {
		given(utilisateurs.listerTout()).willReturn(List.of(compte(7L,
				RoleUtilisateur.SECRETAIRE, true), compte(9L, RoleUtilisateur.MEDECIN, false)));

		var liste = service.listerComptes();

		// Les désactivés figurent (c'est par là qu'on les retrouve pour les
		// réactiver), sans aucune donnée d'authentification (RG-12).
		assertThat(liste).extracting(c -> c.id(), c -> c.actif())
				.containsExactly(tuple(7L, true), tuple(9L, false));
		assertThat(liste.getFirst().role()).isEqualTo("SECRETAIRE");
	}
}
