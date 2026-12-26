package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import com.medirdv.dto.TokenResponse;
import com.medirdv.repository.UtilisateurRepository;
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
import org.springframework.test.context.ActiveProfiles;

/**
 * Parcours complet d'authentification sur un vrai PostgreSQL (Testcontainers) :
 * inscription, connexion, jeton utilisable, refus des accès non autorisés
 * (RG-10, RG-12, RG-17, RG-20). C'est le test d'intégration de sécurité exigé
 * par le plan du sprint S2.
 *
 * La base est partagée par tous les tests de la classe : chaque test utilise un
 * email unique, sinon la première inscription crée le compte et les suivantes
 * tombent sur RG-10.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
// Spring Boot 4 : le bean TestRestTemplate n'est créé que si l'on demande
// explicitement l'auto-configuration dédiée.
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private UtilisateurRepository utilisateurs;

	@Autowired
	private JdbcTemplate jdbc;

	/** Compteur pour générer un email différent à chaque appel. */
	private static final AtomicInteger COMPTEUR_INSCRIPTIONS = new AtomicInteger();

	/** Email jamais réutilisé d'un test à l'autre (base partagée). */
	private static String emailUnique() {
		return "patient" + COMPTEUR_INSCRIPTIONS.incrementAndGet() + "@example.fr";
	}

	/** Corps d'inscription valide, avec l'email demandé. */
	private static String inscription(String email) {
		return """
				{
				  "nom": "Dupont",
				  "prenom": "Marie",
				  "telephone": "06 12 34 56 78",
				  "email": "%s",
				  "motDePasse": "motdepasse123"
				}""".formatted(email);
	}

	private String post(String url, String corps) {
		var reponse = rest.postForEntity(url, entete(corps), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return reponse.getBody();
	}

	private HttpEntity<String> entete(String corps) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		return new HttpEntity<>(corps, entetes);
	}

	private String token(String corps) {
		return rest.postForEntity("/api/auth/inscription", entete(corps), TokenResponse.class)
				.getBody().token();
	}

	private String avecJeton(String jeton) {
		return "Bearer " + jeton;
	}

	@Test
	void inscriptionCreeLeCompteEtRenvoieUnJetonValide() {
		String email = emailUnique();
		String corps = post("/api/auth/inscription", inscription(email));

		assertThat(corps).contains("\"token\"").contains("\"PATIENT\"").contains("Bearer");

		// Le compte existe bien en base, actif et avec un hash (jamais en clair).
		var compte = utilisateurs.findByEmailInsensibleACasse(email);
		assertThat(compte).isPresent();
		assertThat(compte.get().isActif()).isTrue();
		assertThat(compte.get().getMotDePasseHash()).startsWith("$2");

		// Le patient possède sa ligne 1-1 avec le téléphone du formulaire.
		Integer patient = jdbc.queryForObject("""
				SELECT COUNT(*) FROM patient p
				JOIN utilisateur u ON u.id = p.utilisateur_id
				WHERE lower(u.email) = ?""", Integer.class, email);
		assertThat(patient).isEqualTo(1);
	}

	@Test
	void emailDejaUtiliseQuelleQueSoitLaCasseEstRefuse() {
		String email = emailUnique();
		post("/api/auth/inscription", inscription(email));

		// Même email avec une autre casse : RG-10 doit refuser.
		var reponse = rest.postForEntity("/api/auth/inscription",
				entete(inscription(email.toUpperCase())), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-10");
	}

	@Test
	void motDePasseDeSeptCaracteresEstRefuse() {
		var reponse = rest.postForEntity("/api/auth/inscription",
				entete(inscription(emailUnique()).replace("motdepasse123", "septcar")),
				String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-20");
	}

	@Test
	void leJetonValideEstAccepteMaisLeRoleAdminSeulOuvreLesRoutesAdmin() {
		String jeton = token(inscription(emailUnique()));

		var reponse = rest.exchange("/api/admin/secretaires", HttpMethod.GET,
				new HttpEntity<String>(null, headerAvecJeton(jeton)), String.class);

		// Le filtre a accepté le jeton (sinon 401) : le refus vient bien du
		// rôle (403), preuve que l'authentification et l'autorisation sont
		// deux étapes distinctes (RG-12).
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(reponse.getBody()).contains("Accès refusé");
	}

	@Test
	void requeteSansJetonOuJetonFalsifieEstRefusee() {
		post("/api/auth/inscription", inscription(emailUnique()));

		// Aucun jeton.
		var sansJeton = rest.exchange("/api/admin/secretaires", HttpMethod.GET,
				new HttpEntity<String>(new HttpHeaders()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		// Jeton avec une signature altérée (derniers caractères modifiés).
		String jeton = token(inscription(emailUnique()));
		String falsifie = jeton.substring(0, jeton.length() - 3) + "abc";
		var avecFalsification = rest.exchange("/api/admin/secretaires", HttpMethod.GET,
				new HttpEntity<String>(null, headerAvecJeton(falsifie)), String.class);
		assertThat(avecFalsification.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void unPatientNePeutPasCreerDeCompte() {
		String jeton = token(inscription(emailUnique()));

		// RG-12 : le jeton est valide mais le rôle n'est pas ADMIN → 403.
		var reponse = rest.exchange("/api/admin/secretaires", HttpMethod.POST,
				new HttpEntity<>("""
						{"nom": "Martin", "prenom": "Claire", "email": "claire@example.fr"}""",
						headerAvecJeton(jeton)),
				String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void compteDesactiveNePeutPlusSeConnecter() {
		String email = emailUnique();
		post("/api/auth/inscription", inscription(email));

		// RG-17 : on désactive le compte directement en base (la désactivation
		// par l'admin est le sujet de l'issue A4, sprint S3).
		jdbc.update("UPDATE utilisateur SET actif = FALSE WHERE lower(email) = ?", email);

		var reponse = rest.postForEntity("/api/auth/connexion",
				entete(connexion(email, "motdepasse123")), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(reponse.getBody()).contains("RG-17").contains("désactivé");
	}

	@Test
	void emailInconnuEtMauvaisMotDePasseDonnentLaMemeReponse() {
		String email = emailUnique();
		post("/api/auth/inscription", inscription(email));

		var emailInconnu = rest.postForEntity("/api/auth/connexion",
				entete(connexion("inconnu@example.fr", "nimportequoi")), String.class);
		var mauvaisMotDePasse = rest.postForEntity("/api/auth/connexion",
				entete(connexion(email, "nimportequoi")), String.class);

		assertThat(emailInconnu.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(mauvaisMotDePasse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		// Critère P1 : réponse strictement identique, aucun indice sur le
		// champ fautif (pas l'email, pas la mention « inconnu »).
		assertThat(emailInconnu.getBody()).isEqualTo(mauvaisMotDePasse.getBody());
		assertThat(emailInconnu.getBody()).doesNotContain("inconnu@example.fr");
	}

	@Test
	void laSanteRestePubliqueSansJeton() {
		var reponse = rest.getForEntity("/api/health", String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private static String connexion(String email, String motDePasse) {
		return "{\"email\": \"%s\", \"motDePasse\": \"%s\"}".formatted(email, motDePasse);
	}

	private HttpHeaders headerAvecJeton(String jeton) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		entetes.set(HttpHeaders.AUTHORIZATION, avecJeton(jeton));
		return entetes;
	}
}
