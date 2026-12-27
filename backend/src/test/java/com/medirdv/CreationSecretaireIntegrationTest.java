package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.TokenResponse;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Parcours complet A2 sur un vrai PostgreSQL (Testcontainers) : l'admin se
 * connecte, crée un secrétaire, le mot de passe temporaire fonctionne réellement
 * pour une connexion, et les refus RG-10/RG-12 sont vérifiés de bout en bout.
 *
 * Le compte admin est inséré directement en base : l'initialiseur de profil
 * dev ne tourne pas ici (et un compte ADMIN n'existe sur aucune base propre).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CreationSecretaireIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	@Autowired
	private com.medirdv.security.JwtService jwtService;

	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	/** Email unique à chaque appel : la base est partagée entre les tests. */
	private static String emailUnique() {
		return "admin" + COMPTEUR.incrementAndGet() + "@example.fr";
	}

	private HttpEntity<String> entete(String corps) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		return new HttpEntity<>(corps, entetes);
	}

	private HttpHeaders enteteAdmin(String jeton) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		entetes.set(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
		return entetes;
	}

	/** Insère un compte ADMIN actif et renvoie son mot de passe en clair. */
	private String creerAdminDirectementEnBase() {
		String email = emailUnique();
		String motDePasse = "motDePasseAdmin123";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Admin', 'Test', 'ADMIN', TRUE)""",
				email, encodeurMotsDePasse.encode(motDePasse));
		return email;
	}

	private String connecter(String email, String motDePasse) {
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("{\"email\": \"%s\", \"motDePasse\": \"%s\"}".formatted(email, motDePasse)),
				TokenResponse.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return reponse.getBody().token();
	}

	@Test
	void unAdminCreeUnSecretaireQuiPeutSeConnecterAvecLeMotDePasseTemporaire() {
		String emailAdmin = creerAdminDirectementEnBase();
		String jetonAdmin = connecter(emailAdmin, "motDePasseAdmin123");

		String emailSecretaire = emailUnique();
		var creation = rest.postForEntity("/api/admin/secretaires",
				new HttpEntity<>("""
						{"nom": "Martin", "prenom": "Claire", "email": "%s"}"""
						.formatted(emailSecretaire),
						enteteAdmin(jetonAdmin)),
				CompteCreeResponse.class);

		// 201 et réponse attendue par A2 : rôle + mot de passe affiché une fois.
		assertThat(creation.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var compte = creation.getBody();
		assertThat(compte.role()).isEqualTo("SECRETAIRE");
		assertThat(compte.motDePasseTemporaire()).isNotNull().hasSizeGreaterThanOrEqualTo(8);

		// RG-19 : le flag est posé en base, et seul le hash y est stocké.
		Boolean temporaire = jdbc.queryForObject(
				"SELECT mot_de_passe_temporaire FROM utilisateur WHERE lower(email) = ?",
				Boolean.class, emailSecretaire);
		assertThat(temporaire).isTrue();

		// Le mot de passe temporaire fonctionne réellement (hash vérifié par
		// la connexion) et donne bien le rôle SECRETAIRE.
		String jetonSecretaire = connecter(emailSecretaire, compte.motDePasseTemporaire());
		var claims = jwtService.lire(jetonSecretaire);
		assertThat(claims.get("role", String.class)).isEqualTo("SECRETAIRE");
		assertThat(claims.get("email", String.class)).isEqualTo(emailSecretaire);
	}

	@Test
	void emailDejaUtiliseQuelleQueSoitLaCasseEstRefuse() {
		String jetonAdmin = connecter(creerAdminDirectementEnBase(), "motDePasseAdmin123");
		String email = emailUnique();
		var corps = """
				{"nom": "Martin", "prenom": "Claire", "email": "%s"}""".formatted(email);

		var premiere = rest.postForEntity("/api/admin/secretaires",
				new HttpEntity<>(corps, enteteAdmin(jetonAdmin)), String.class);
		assertThat(premiere.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// RG-10 : même email en majuscules → refus.
		var seconde = rest.postForEntity("/api/admin/secretaires",
				new HttpEntity<>(corps.replace(email, email.toUpperCase()),
						enteteAdmin(jetonAdmin)),
				String.class);
		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(seconde.getBody()).contains("RG-10");
	}

	@Test
	void sansJetonOuAvecUnRolePatientLaCreationEstRefusee() {
		String jetonAdmin = connecter(creerAdminDirectementEnBase(), "motDePasseAdmin123");
		String emailSecretaire = emailUnique();
		String corps = """
				{"nom": "Martin", "prenom": "Claire", "email": "%s"}"""
				.formatted(emailSecretaire);

		// Aucun jeton → 401 (RG-12 : la route est protégée avant le contrôleur).
		var sansJeton = rest.postForEntity("/api/admin/secretaires",
				entete(corps), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		// Jeton de patient → 403 : le jeton passe, le rôle non.
		String jetonPatient = rest.postForEntity("/api/auth/inscription", entete("""
				{"nom": "Dupont", "prenom": "Marie", "telephone": "06 12 34 56 78",
				 "email": "%s", "motDePasse": "motdepasse123"}"""
				.formatted(emailUnique())), TokenResponse.class).getBody().token();
		var avecRolePatient = rest.postForEntity("/api/admin/secretaires",
				new HttpEntity<>(corps, enteteAdmin(jetonPatient)), String.class);
		assertThat(avecRolePatient.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

		// Aucun des deux refus n'a créé de compte pour cet email.
		Integer creations = jdbc.queryForObject(
				"SELECT COUNT(*) FROM utilisateur WHERE lower(email) = ?",
				Integer.class, emailSecretaire);
		assertThat(creations).isZero();
	}
}
