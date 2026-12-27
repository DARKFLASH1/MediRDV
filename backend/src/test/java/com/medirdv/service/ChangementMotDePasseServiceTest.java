package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.dto.ChangerMotDePasseRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.UtilisateurConnecte;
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
 * Changement de mot de passe (RG-19) : vérifie que le hash est remplacé, que
 * le verrou tombe dans la foulée, et que le mot de passe actuel est exigé.
 */
@ExtendWith(MockitoExtension.class)
class ChangementMotDePasseServiceTest {

	private static final String ANCIEN_HASH = new BCryptPasswordEncoder().encode("AncienMotDePasse1");

	@Mock
	private UtilisateurRepository utilisateurs;

	@Mock
	private com.medirdv.security.JwtService jwtService;

	/** Vrai BCrypt : le hash doit réellement correspondre au clair. */
	private final PasswordEncoder encodeurMotsDePasse = new BCryptPasswordEncoder();

	private ChangementMotDePasseService service;

	@BeforeEach
	void initialiser() {
		service = new ChangementMotDePasseService(utilisateurs, encodeurMotsDePasse, jwtService);
	}

	private static final UtilisateurConnecte CONNECTE =
			new UtilisateurConnecte(1L, "claire@example.fr", RoleUtilisateur.MEDECIN, true);

	/** Compte dont le hash est {@link #ANCIEN_HASH}, encore marqué temporaire. */
	private Utilisateur compteVerrouille() {
		var compte = new Utilisateur("claire@example.fr", ANCIEN_HASH, "Martin", "Claire",
				RoleUtilisateur.MEDECIN, true, true);
		ReflectionTestUtils.setField(compte, "id", 1L);
		return compte;
	}

	private static ChangerMotDePasseRequest demande(String actuel, String nouveau) {
		return new ChangerMotDePasseRequest(actuel, nouveau);
	}

	@Test
	void changementReussiRemplaceLeHashEtLeveLeVerrou() {
		given(utilisateurs.findById(1L)).willReturn(Optional.of(compteVerrouille()));
		// Le service réémet un jeton : un jeton reste immuable (ADR 0004).
		given(jwtService.generer(any())).willReturn("jeton-propre");
		given(jwtService.getDureeValiditeSecondes()).willReturn(1800L);

		var reponse = service.changerMotDePasse(CONNECTE,
				demande("AncienMotDePasse1", "NouveauMotDePasse2"));

		ArgumentCaptor<Utilisateur> capteur = ArgumentCaptor.forClass(Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		var enregistre = capteur.getValue();

		// Le nouveau mot de passe est le seul qui ouvre le compte…
		assertThat(encodeurMotsDePasse.matches("NouveauMotDePasse2",
				enregistre.getMotDePasseHash())).isTrue();
		assertThat(enregistre.getMotDePasseHash()).isNotEqualTo(ANCIEN_HASH);
		// …et le verrou RG-19 tombe en même temps (une seule écriture).
		assertThat(enregistre.isMotDePasseTemporaire()).isFalse();

		// Le jeton renvoyé ne porte plus le verrou : le client le remplace.
		assertThat(reponse.token()).isEqualTo("jeton-propre");
		assertThat(reponse.motDePasseTemporaire()).isFalse();
		assertThat(reponse.role()).isEqualTo("MEDECIN");
	}

	@Test
	void mauvaisMotDePasseActuelEstRefuseSansEcriture() {
		given(utilisateurs.findById(1L)).willReturn(Optional.of(compteVerrouille()));

		assertThatThrownBy(() -> service.changerMotDePasse(CONNECTE,
				demande("FauxMotDePasse1", "NouveauMotDePasse2")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("mot de passe actuel");

		// Aucune écriture : le verrou reste en place.
		verify(utilisateurs, never()).save(any());
	}

	@Test
	void nouveauMotDePasseIdentiqueALAncienEstRefuse() {
		given(utilisateurs.findById(1L)).willReturn(Optional.of(compteVerrouille()));

		assertThatThrownBy(() -> service.changerMotDePasse(CONNECTE,
				demande("AncienMotDePasse1", "AncienMotDePasse1")))
				.isInstanceOf(ExceptionMetier.class)
				.hasMessageContaining("différent");

		verify(utilisateurs, never()).save(any());
	}

	@Test
	void compteIntrouvableRenvoie401() {
		given(utilisateurs.findById(1L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.changerMotDePasse(CONNECTE,
				demande("AncienMotDePasse1", "NouveauMotDePasse2")))
				.isInstanceOf(EchecAuthentification.class);
	}
}
