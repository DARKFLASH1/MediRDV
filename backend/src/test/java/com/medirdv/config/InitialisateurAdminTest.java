package com.medirdv.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Initialisation du premier compte ADMIN (décision issue #7) : créée seulement
 * en profil dev, seulement si aucune donnée secrète manque, jamais deux fois.
 */
@ExtendWith(MockitoExtension.class)
class InitialisateurAdminTest {

	@Mock
	private UtilisateurRepository utilisateurs;

	private final PasswordEncoder encodeurMotsDePasse = new BCryptPasswordEncoder();

	/** Fabrique un initialiseur avec les variables d'environnement voulues. */
	private InitialisateurAdmin avec(String email, String motDePasse) {
		return new InitialisateurAdmin(utilisateurs, encodeurMotsDePasse, email, motDePasse);
	}

	@Test
	void creeLeCompteAdminQuandAucunNExiste() {
		given(utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)).willReturn(false);
		given(utilisateurs.existeAvecEmailInsensibleACasse("admin@medirdv.local"))
				.willReturn(false);

		avec("admin@medirdv.local", "motdepasse123").run(null);

		ArgumentCaptor<Utilisateur> capteur = ArgumentCaptor.forClass(Utilisateur.class);
		verify(utilisateurs).save(capteur.capture());
		var admin = capteur.getValue();
		assertThat(admin.getRole()).isEqualTo(RoleUtilisateur.ADMIN);
		assertThat(admin.isActif()).isTrue();
		// Mot de passe défini par l'opérateur : pas marqué temporaire (RG-19).
		assertThat(admin.isMotDePasseTemporaire()).isFalse();
		// Jamais stocké en clair.
		assertThat(encodeurMotsDePasse.matches("motdepasse123", admin.getMotDePasseHash()))
				.isTrue();
	}

	@Test
	void neRienFaitSiUnAdminExisteDeja() {
		given(utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)).willReturn(true);

		avec("admin@medirdv.local", "motdepasse123").run(null);

		verify(utilisateurs, never()).save(any());
	}

	@Test
	void neRienFaitSansEmail() {
		given(utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)).willReturn(false);

		avec("", "motdepasse123").run(null);

		// Pas d'identifiant de secours codé en dur : pas de compte créé.
		verify(utilisateurs, never()).save(any());
	}

	@Test
	void neRienFaitAvecUnMotDePasseTropCourt() {
		given(utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)).willReturn(false);

		avec("admin@medirdv.local", "court").run(null);

		// RG-20 : un mot de passe de moins de 8 caractères ne passe pas.
		verify(utilisateurs, never()).save(any());
	}

	@Test
	void neRienFaitSiEmailDejaPrisParUnAutreRole() {
		given(utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)).willReturn(false);
		given(utilisateurs.existeAvecEmailInsensibleACasse("admin@medirdv.local"))
				.willReturn(true);

		avec("admin@medirdv.local", "motdepasse123").run(null);

		// RG-10 : on ne transforme pas un compte existant en admin.
		verify(utilisateurs, never()).save(any());
	}
}
