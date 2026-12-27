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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

/**
 * Parcours complet A1 + RG-19 sur un vrai PostgreSQL (Testcontainers) : l'admin
 * crée un compte médecin, le médecin se connecte, le verrou lui refuse toute
 * action (423), il change son mot de passe, puis le verrou tombe et les règles
 * de rôle habituelles s'appliquent de nouveau.
 *
 * Le compte admin est inséré directement en base (l'initialiseur de profil dev
 * ne tourne pas ici) ; le médecin, lui, est créé par l'API comme dans la vraie
 * utilisation.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CreationMedecinIntegrationTest {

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

	/** Lit un nombre d'un corps JSON de l'API. */
	private long lireLong(String corpsJson, String champ) {
		try {
			return mapper.readTree(corpsJson).get(champ).longValue();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corpsJson, e);
		}
	}

	/** Insère un compte ADMIN actif et renvoie son jeton de connexion. */
	private String jetonAdmin() {
		String email = cleUnique("admin11") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Admin', 'Test', 'ADMIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasseAdmin123"));
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s", "motDePasse": "motDePasseAdmin123"}""".formatted(email),
						enteteJson()),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	@Test
	void unMedecinDoitChangerSonMotDePasseAvantTouteAction() {
		String jetonAdmin = jetonAdmin();
		String identifiant = cleUnique("docteur");

		// --- A3 : la spécialité doit exister avant de pouvoir créer le médecin.
		var creationSpecialite = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(cleUnique("CardiologieMedecin")),
						enteteAutorisee(jetonAdmin)),
				String.class);
		assertThat(creationSpecialite.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long specialiteId = lireLong(creationSpecialite.getBody(), "id");

		// --- A1 : le compte est créé, le mot de passe temporaire n'apparaît qu'une fois.
		var creationMedecin = rest.postForEntity("/api/admin/medecins",
				entete("""
						{"nom": "Martin", "prenom": "Claire", "email": "%s@example.fr",
						 "specialiteId": %d}""".formatted(identifiant, specialiteId),
						enteteAutorisee(jetonAdmin)),
				String.class);
		assertThat(creationMedecin.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(lire(creationMedecin.getBody(), "role")).isEqualTo("MEDECIN");
		String ancienMotDePasse = lire(creationMedecin.getBody(), "motDePasseTemporaire");
		assertThat(ancienMotDePasse).hasSizeGreaterThanOrEqualTo(8);

		// --- Première connexion : le serveur signale que le verrou est en place.
		var connexion = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s@example.fr", "motDePasse": "%s"}"""
						.formatted(identifiant, ancienMotDePasse),
						enteteJson()),
				String.class);
		assertThat(connexion.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(lire(connexion.getBody(), "motDePasseTemporaire")).isEqualTo("true");
		String jetonMedecin = lire(connexion.getBody(), "token");

		// --- RG-19 : toute autre action est refusée, même pour une route dont
		// le médecin aurait le droit (423 avant même le contrôle de rôle).
		var verrouille = rest.exchange("/api/admin/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonMedecin)), String.class);
		assertThat(verrouille.getStatusCode()).isEqualTo(HttpStatus.LOCKED);
		assertThat(verrouille.getBody()).contains("RG-19");

		// --- La route de sortie du verrou reste accessible (liste hors verrou).
		var mauvaisActuel = rest.exchange("/api/auth/mot-de-passe", HttpMethod.PUT,
				entete("""
						{"motDePasseActuel": "FauxMotDePasse1",
						 "nouveauMotDePasse": "NouveauMotDePasse2"}""",
						enteteAutorisee(jetonMedecin)),
				String.class);
		assertThat(mauvaisActuel.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(mauvaisActuel.getBody()).contains("mot de passe actuel");

		// --- Changement correct : le verrou tombe (200 + nouveau jeton, le
		// jeton reste immuable — la claim n'y serait plus à jour sinon).
		var change = rest.exchange("/api/auth/mot-de-passe", HttpMethod.PUT,
				entete("""
						{"motDePasseActuel": "%s", "nouveauMotDePasse": "NouveauMotDePasse2"}"""
						.formatted(ancienMotDePasse),
						enteteAutorisee(jetonMedecin)),
				String.class);
		assertThat(change.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(lire(change.getBody(), "motDePasseTemporaire")).isEqualTo("false");
		String jetonApresChangement = lire(change.getBody(), "token");

		// --- L'ancien jeton porte toujours la claim « temporaire » : il reste
		// verrouillé (raison pour laquelle le service en réémet un).
		var ancienJeton = rest.exchange("/api/admin/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonMedecin)), String.class);
		assertThat(ancienJeton.getStatusCode()).isEqualTo(HttpStatus.LOCKED);

		// --- Le nouveau jeton n'est plus verrouillé : les règles habituelles
		// reprennent — ce n'est pas un admin, donc 403, et surtout plus 423.
		var apresVerrou = rest.exchange("/api/admin/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonApresChangement)), String.class);
		assertThat(apresVerrou.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

		// --- Reconnexion : le flag est tombé, l'ancien mot de passe ne vaut plus.
		var reconnexion = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s@example.fr", "motDePasse": "NouveauMotDePasse2"}"""
						.formatted(identifiant),
						enteteJson()),
				String.class);
		assertThat(reconnexion.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(lire(reconnexion.getBody(), "motDePasseTemporaire")).isEqualTo("false");

		var ancienRefuse = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s@example.fr", "motDePasse": "%s"}"""
						.formatted(identifiant, ancienMotDePasse),
						enteteJson()),
				String.class);
		assertThat(ancienRefuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		// --- L'admin, lui, n'est jamais verrouillé : la liste est accessible
		// et contient bien le nouveau médecin.
		var listeAdmin = rest.exchange("/api/admin/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonAdmin)), String.class);
		assertThat(listeAdmin.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(listeAdmin.getBody()).contains(identifiant + "@example.fr");
	}
}
