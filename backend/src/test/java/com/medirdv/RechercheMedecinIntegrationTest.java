package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Recherche de médecin (P2, sprint S4) sur un vrai PostgreSQL (Testcontainers) :
 * filtre par spécialité, recherche par partie du nom sans casse ni accents,
 * et RG-17 (un médecin désactivé n'apparaît pas dans les résultats).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RechercheMedecinIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	@Autowired
	private ObjectMapper mapper;

	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	private static String cleUnique(String prefixe) {
		return prefixe + COMPTEUR.incrementAndGet();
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

	/** Insère un compte ADMIN actif et renvoie son jeton. */
	private String jetonAdmin() {
		String email = cleUnique("rech-admin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Admin', 'Test', 'ADMIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"));
		var reponse = rest.postForEntity("/api/auth/connexion",
				new HttpEntity<>("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	private String lire(String corps, String champ) {
		try {
			return mapper.readTree(corps).get(champ).asString();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corps, e);
		}
	}

	private JsonNode json(String corps) {
		try {
			return mapper.readTree(corps);
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corps, e);
		}
	}

	/** Crée une spécialité par l'API (A3) et renvoie son identifiant. */
	private long creerSpecialite(String jeton, String nom) {
		var reponse = rest.postForEntity("/api/admin/specialites",
				new HttpEntity<>("{\"nom\": \"%s\"}".formatted(nom), enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return json(reponse.getBody()).get("id").longValue();
	}

	/** Insère directement un médecin (compte + profil) avec l'état actif choisi. */
	private long creerMedecin(String nom, String prenom, long specialiteId, boolean actif) {
		String email = cleUnique("rech-medecin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, ?, ?, 'MEDECIN', ?)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), nom, prenom, actif);
		Long id = jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
		jdbc.update("INSERT INTO medecin (utilisateur_id, specialite_id) VALUES (?, ?)",
				id, specialiteId);
		return id;
	}

	/** Appelle GET /api/medecins avec les filtres non nuls (valeurs ASCII). */
	private JsonNode rechercher(String jeton, String specialite, String nom) {
		var requete = HttpMethod.GET;
		StringBuilder chemin = new StringBuilder("/api/medecins");
		var parametres = new ArrayList<String>();
		if (specialite != null) {
			parametres.add("specialite=" + specialite);
		}
		if (nom != null) {
			parametres.add("nom=" + nom);
		}
		if (!parametres.isEmpty()) {
			chemin.append('?').append(String.join("&", parametres));
		}
		var reponse = rest.exchange(chemin.toString(), requete,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return json(reponse.getBody());
	}

	private static List<Long> ids(JsonNode liste) {
		var ids = new ArrayList<Long>();
		for (var element : liste) {
			ids.add(element.get("id").longValue());
		}
		return ids;
	}

	@Test
	void laRechercheParSpecialiteNeRenvoieQueLesMedecinsActifsDeCetteSpecialite() {
		String jeton = jetonAdmin();
		String suffixe = cleUnique("Spec");
		long cardioId = creerSpecialite(jeton, "Cardiologie" + suffixe);
		long pediatrieId = creerSpecialite(jeton, "Pédiatrie" + suffixe);
		long cardio = creerMedecin("Benali", "Karim", cardioId, true);
		long cardioDesactive = creerMedecin("Dupont", "Jean", cardioId, false);
		long pediatre = creerMedecin("Lefèvre", "Élodie", pediatrieId, true);

		// P2 : filtre par spécialité, sans casse ni accents, et RG-17 : le
		// médecin désactivé n'apparaît jamais.
		var resultat = rechercher(jeton, "pediatrie" + suffixe, null);
		assertThat(ids(resultat)).containsExactly(pediatre);

		var tousCardio = rechercher(jeton, "CARDIOLOGIE" + suffixe, null);
		assertThat(ids(tousCardio)).contains(cardio).doesNotContain(cardioDesactive);

		// Une spécialité inconnue ne donne aucun résultat.
		assertThat(rechercher(jeton, "Inconnue" + suffixe, null)).isEmpty();
	}

	@Test
	void laRechercheParNomIgnoreCasseEtAccentsEtExclutLesDesactives() {
		String jeton = jetonAdmin();
		long specialiteId = creerSpecialite(jeton, cleUnique("Spec"));
		long actif = creerMedecin("Lefèvre", "Élodie", specialiteId, true);
		long desactive = creerMedecin("Lefevre", "Paul", specialiteId, false);
		creerMedecin("Martin", "Claire", specialiteId, true);

		var resultat = rechercher(jeton, null, "lefevre");
		// P2 : « lefevre » retrouve « Lefèvre » ; RG-17 : pas le désactivé.
		assertThat(ids(resultat)).containsExactly(actif).doesNotContain(desactive);

		assertThat(ids(rechercher(jeton, null, "elodie"))).containsExactly(actif);
		assertThat(rechercher(jeton, null, "personne")).isEmpty();
	}

	@Test
	void leProfilDunMedecinDesactiveEstIntrouvable() {
		String jeton = jetonAdmin();
		long specialiteId = creerSpecialite(jeton, cleUnique("Spec"));
		long desactive = creerMedecin("Lefèvre", "Élodie", specialiteId, false);

		var reponse = rest.exchange("/api/medecins/" + desactive + "/creneaux", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}
}
