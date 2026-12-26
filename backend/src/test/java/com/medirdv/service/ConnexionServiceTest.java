package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.ConnexionRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.JwtService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Règles de connexion (P1) : refus identique pour email inconnu et mot de
 * passe faux (sans révéler lequel), et RG-17 pour un compte désactivé.
 */
@ExtendWith(MockitoExtension.class)
class ConnexionServiceTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	@Mock
	private PasswordEncoder encodeurMotsDePasse;

	@Mock
	private JwtService jwtService;

	@InjectMocks
	private ConnexionService service;

	private static final String HASH = "$2a$10$hashDeTest";

	private Utilisateur compteActif() {
		return new Utilisateur("marie@example.fr", HASH, "Dupont", "Marie",
				RoleUtilisateur.PATIENT, true, false);
	}

	private Utilisateur compteDesactive() {
		return new Utilisateur("marie@example.fr", HASH, "Dupont", "Marie",
				RoleUtilisateur.PATIENT, false, false);
	}

	@Test
	void connexionReussieRenvoieLeJeton() {
		given(utilisateurs.findByEmailInsensibleACasse("marie@example.fr"))
				.willReturn(Optional.of(compteActif()));
		given(encodeurMotsDePasse.matches("motdepasse123", HASH)).willReturn(true);
		given(jwtService.generer(any())).willReturn("jeton-signé");
		given(jwtService.getDureeValiditeSecondes()).willReturn(1800L);

		var reponse = service.connecter(new ConnexionRequest("marie@example.fr", "motdepasse123"));

		assertThat(reponse.token()).isEqualTo("jeton-signé");
		assertThat(reponse.role()).isEqualTo("PATIENT");
		assertThat(reponse.nom()).isEqualTo("Dupont");
	}

	@Test
	void emailInconnuEtMauvaisMotDePasseProduisentExactementLeMemeRefus() {
		var demande = new ConnexionRequest("inconnu@example.fr", "mauvais");

		// Cas 1 : aucun compte pour cet email.
		given(utilisateurs.findByEmailInsensibleACasse("inconnu@example.fr"))
				.willReturn(Optional.empty());
		var refusEmailInconnu = catchThrowable(() -> service.connecter(demande));

		// Cas 2 : le compte existe mais le mot de passe est faux.
		given(utilisateurs.findByEmailInsensibleACasse("marie@example.fr"))
				.willReturn(Optional.of(compteActif()));
		given(encodeurMotsDePasse.matches("mauvais", HASH)).willReturn(false);
		var refusMotDePasse = catchThrowable(
				() -> service.connecter(new ConnexionRequest("marie@example.fr", "mauvais")));

		// Critère P1 : même message, aucun détail sur le champ fautif,
		// aucune référence de règle (on n'est pas dans une règle métier).
		assertThat(refusEmailInconnu)
				.isInstanceOf(EchecAuthentification.class)
				.hasMessage(refusMotDePasse.getMessage());
		assertThat(refusEmailInconnu.getMessage()).doesNotContain("@");
		assertThat(refusEmailInconnu)
				.extracting("codeRegle")
				.isNull();

		// Aucun jeton n'est émis dans les deux cas.
		verify(jwtService, never()).generer(any());
	}

	@Test
	void compteDesactiveEstRefuseMemeAvecLesBonsIdentifiants() {
		given(utilisateurs.findByEmailInsensibleACasse("marie@example.fr"))
				.willReturn(Optional.of(compteDesactive()));
		given(encodeurMotsDePasse.matches("motdepasse123", HASH)).willReturn(true);

		assertThatThrownBy(
				() -> service.connecter(new ConnexionRequest("marie@example.fr", "motdepasse123")))
				.isInstanceOf(EchecAuthentification.class)
				.hasMessageContaining("désactivé")
				.satisfies(e -> assertThat(((EchecAuthentification) e).getCodeRegle())
						.isEqualTo("RG-17"));

		// RG-17 : pas de jeton pour un compte désactivé.
		verify(jwtService, never()).generer(any());
	}
}
