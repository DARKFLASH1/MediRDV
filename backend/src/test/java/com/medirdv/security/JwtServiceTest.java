package com.medirdv.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Cycle de vie du jeton JWT (ADR 0002) : émission avec les bonnes claims,
 * rejet d'un jeton falsifié ou expiré, et refus d'une clé trop courte.
 */
class JwtServiceTest {

	private static final String CLE_DE_TEST = "cle-de-test-suffisamment-longue-pour-hs256-000000";

	private final JwtService service =
			new JwtService(new JwtProperties(CLE_DE_TEST, Duration.ofMinutes(30)));

	private Utilisateur utilisateur() {
		return new Utilisateur("marie@example.fr", "$2a$hash", "Dupont", "Marie",
				RoleUtilisateur.PATIENT, true, false);
	}

	@Test
	void leJetonContientLIdentiteEtLaRole() {
		// L'entité de test n'a pas d'id (jamais persistée) : on vérifie sur un
		// objet avec un id renseigné via réflexion ? Non — simpler : on teste
		// les claims lisibles et la structure.
		String jeton = service.generer(utilisateur());

		var claims = service.lire(jeton);
		assertThat(claims.get("email", String.class)).isEqualTo("marie@example.fr");
		assertThat(claims.get("role", String.class)).isEqualTo("PATIENT");
		assertThat(claims.getIssuedAt()).isNotNull();
		assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
		// Le secret n'apparaît jamais dans le jeton.
		assertThat(jeton).doesNotContain(CLE_DE_TEST).doesNotContain("$2a$hash");
	}

	@Test
	void unJetonFalsifieEstRejete() {
		String jeton = service.generer(utilisateur());
		String falsifie = jeton.substring(0, jeton.length() - 2) + "xx";

		assertThatThrownBy(() -> service.lire(falsifie))
				.isInstanceOf(JwtException.class);
	}

	@Test
	void unJetonExpirantDansLePasseEstRejete() {
		var expire = new JwtService(new JwtProperties(CLE_DE_TEST, Duration.ofSeconds(-5)));

		String jeton = expire.generer(utilisateur());

		assertThatThrownBy(() -> service.lire(jeton))
				.isInstanceOf(ExpiredJwtException.class);
	}

	@Test
	void uneCléTropCourteEmpecheLeDemarrage() {
		var tropCourte = new JwtProperties("court", Duration.ofMinutes(30));

		assertThatThrownBy(() -> new JwtService(tropCourte))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32");
	}
}
