package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Parcours complets A4 + RG-17 sur un vrai PostgreSQL (Testcontainers) :
 * l'administrateur désactive un compte (la personne ne peut plus se connecter,
 * ses données restent consultables), le réactive, et ne peut pas se
 * désactiver lui-même.
 *
 * Le refus « médecin avec rendez-vous actifs à venir » n'est pas testable
 * ici : la table {@code rendez_vous} arrive en S4 (issue #15) — il est
 * couvert en unitaire par {@code CompteAdminServiceTest} (ADR 0005). Les
 * comptes cibles sont insérés directement en base : le médecin créé par
 * l'API serait verrouillé RG-19 (couvert par {@link CreationMedecinIntegrationTest}).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ActivationCompteIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	/** Jackson 3 (Spring Boot 4) : pour lire les corps JSON de l'API. */
	@Autowired
	private ObjectMapper mapper;

	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	/** Identifiant unique à chaque appel : la base est partagée entre les tests. */
	private static String cleUnique(String prefixe) {
		return prefixe + COMPTEUR.incrementAndGet();
	}

	private static HttpEntity<String> entete(String corps, HttpHeaders entetes) {
		return new HttpEntity<>(corps, entetes);
	}

	private static HttpHeaders enteteJson() {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		return entetes;
	}

	private static HttpHeaders enteteAutorisee(String jeton) {
		var entetes = enteteJson();
		entetes.set(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
		return entetes;
	}

	/** Lit une chaîne d'un corps JSON de l'API. */
	private String lire(String corpsJson, String champ) {
		try {
			return mapper.readTree(corpsJson).get(champ).asString();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corpsJson, e);
		}
	}

	/** Parse un corps JSON de l'API. */
	private JsonNode json(String corpsJson) {
		try {
			return mapper.readTree(corpsJson);
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corpsJson, e);
		}
	}

	/** Insère un compte du rôle donné et renvoie son identifiant. */
	private long insererCompte(String prefixe, String role) {
		String email = cleUnique(prefixe) + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Test', 'Compte', ?, TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), role);
		Long id = jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
		return id;
	}

	/** Jeton d'un compte inséré en base (mot de passe toujours le même). */
	private String jetonDuCompte(long compteId) {
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, compteId);
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	/** Insère un compte ADMIN actif et renvoie son jeton de connexion. */
	private String jetonAdmin() {
		return jetonDuCompte(insererCompte("act-admin", "ADMIN"));
	}

	/** Désactive ou réactive un compte via l'API, renvoie la réponse. */
	private String changerActivation(String jeton, long compteId, boolean actif) {
		var reponse = rest.exchange("/api/admin/comptes/" + compteId, HttpMethod.PATCH,
				entete("{\"actif\": %s}".formatted(actif), enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return reponse.getBody();
	}

	/** Tente de désactiver, sans exiger le succès : renvoie le code HTTP. */
	private HttpStatusCode tenterDesactivation(String jeton, long compteId) {
		var reponse = rest.exchange("/api/admin/comptes/" + compteId, HttpMethod.PATCH,
				entete("{\"actif\": false}", enteteAutorisee(jeton)), String.class);
		return reponse.getStatusCode();
	}

	/** Tente une connexion, renvoie le code HTTP. */
	private HttpStatusCode tenterConnexion(String email) {
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()),
				String.class);
		return reponse.getStatusCode();
	}

	/** Trouve un compte par identifiant dans la liste de l'espace admin. */
	private JsonNode trouverCompte(String jeton, long compteId) {
		var reponse = rest.exchange("/api/admin/comptes", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		for (var compte : json(reponse.getBody())) {
			if (compte.get("id").asLong() == compteId) {
				return compte;
			}
		}
		throw new AssertionError("Compte " + compteId + " absent de la liste");
	}

	@Test
	void unCompteDesactiveNePeutPlusSeConnecterEtResteConsultable() {
		String jeton = jetonAdmin();
		// Compte au mot de passe connu : la création par l'API renvoie un
		// mot de passe temporaire aléatoire (couvert par
		// CreationSecretaireIntegrationTest).
		long compteId = insererCompte("act-sec", "SECRETAIRE");
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, compteId);

		// Désactivation : la personne ne peut plus se connecter (RG-17)…
		var desactive = json(changerActivation(jeton, compteId, false));
		assertThat(desactive.get("actif").asBoolean()).isFalse();
		assertThat(tenterConnexion(email)).isEqualTo(HttpStatus.UNAUTHORIZED);

		// … mais le compte reste listé, ses données consultables : c'est par
		// cette liste qu'on le retrouve pour le réactiver.
		var compte = trouverCompte(jeton, compteId);
		assertThat(compte.get("actif").asBoolean()).isFalse();
		assertThat(compte.get("email").asString()).isEqualTo(email);

		// Réactivation : la connexion redevient possible.
		var reactive = json(changerActivation(jeton, compteId, true));
		assertThat(reactive.get("actif").asBoolean()).isTrue();
		assertThat(tenterConnexion(email)).isEqualTo(HttpStatus.OK);
	}

	@Test
	void unAdminNePeutPasDesactiverSonPropreCompte() {
		// Son propre compte, identifiant connu : c'est lui qui tente l'action.
		long moi = insererCompte("act-admin-moi", "ADMIN");
		String jeton = jetonDuCompte(moi);

		assertThat(tenterDesactivation(jeton, moi)).isEqualTo(HttpStatus.BAD_REQUEST);

		// Toujours actif : le refus n'a rien écrit (RG-17).
		assertThat(trouverCompte(jeton, moi).get("actif").asBoolean()).isTrue();
	}

	@Test
	void unMedecinDesactiveNePeutPlusSeConnecterMaisResteListe() {
		String jeton = jetonAdmin();
		// Spécialité créée par l'API (A3), médecin inséré en base directement.
		var specialite = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(cleUnique("CardiologieAct")),
						enteteAutorisee(jeton)),
				String.class);
		assertThat(specialite.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long specialiteId = json(specialite.getBody()).get("id").longValue();

		String email = cleUnique("act-medecin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Docteur', 'Test', 'MEDECIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"));
		Long compteId = jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
		jdbc.update("INSERT INTO medecin (utilisateur_id, specialite_id) VALUES (?, ?)",
				compteId, specialiteId);

		// Désactivation puis refus de connexion (RG-17).
		assertThat(json(changerActivation(jeton, compteId, false)).get("actif").asBoolean())
				.isFalse();
		assertThat(tenterConnexion(email)).isEqualTo(HttpStatus.UNAUTHORIZED);

		// L'admin le retrouve dans les deux listes (aucune donnée perdue).
		var reponseMedecins = rest.exchange("/api/admin/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		for (var medecin : json(reponseMedecins.getBody())) {
			if (medecin.get("id").longValue() == compteId) {
				assertThat(medecin.get("actif").asBoolean()).isFalse();
			}
		}
		assertThat(trouverCompte(jeton, compteId).get("actif").asBoolean()).isFalse();

		// Réactivation : la connexion redevient possible.
		changerActivation(jeton, compteId, true);
		assertThat(tenterConnexion(email)).isEqualTo(HttpStatus.OK);
	}

	@Test
	void unMedecinNePeutPasGererLesComptes() {
		long medecinId = insererCompte("act-med-token", "MEDECIN");
		String jetonMedecin = jetonDuCompte(medecinId);
		long cible = insererCompte("act-cible", "SECRETAIRE");

		// RG-12 : rôle insuffisant → 403, et rien n'est écrit.
		assertThat(tenterDesactivation(jetonMedecin, cible)).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(trouverCompte(jetonAdmin(), cible).get("actif").asBoolean()).isTrue();
	}
}
