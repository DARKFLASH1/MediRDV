package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
 * Parcours complet M1 + RG-08/RG-09/RG-12 sur un vrai PostgreSQL
 * (Testcontainers) : un médecin définit ses plages hebdomadaires — ajouts,
 * modifications, suppressions — et le serveur refuse les plages invalides.
 *
 * Le compte admin et le médecin direct sont insérés en base (le médecin créé
 * par l'API serait verrouillé RG-19 : ce parcours est couvert par
 * {@link CreationMedecinIntegrationTest}). Les contraintes {@code CHECK} de
 * la migration V4 sont testées en SQL direct, l'application les rendant
 * inaccessibles par l'API.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DisponibiliteIntegrationTest {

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

	/** Insère un compte ADMIN actif et renvoie son jeton de connexion. */
	private String jetonAdmin() {
		String email = cleUnique("disp-admin") + "@example.fr";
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

	/**
	 * Médecin direct en base : {@code mot_de_passe_temporaire} vaut FALSE par
	 * défaut, il n'est donc pas verrouillé (RG-19) et peut se connecter tel quel.
	 */
	private long creerMedecinDirect(long specialiteId) {
		String email = cleUnique("disp-medecin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Docteur', 'Test', 'MEDECIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"));
		Long utilisateurId = jdbc.queryForObject(
				"SELECT id FROM utilisateur WHERE lower(email) = ?", Long.class, email);
		jdbc.update("INSERT INTO medecin (utilisateur_id, specialite_id) VALUES (?, ?)",
				utilisateurId, specialiteId);
		return utilisateurId;
	}

	/** Spécialité créée par l'API (A3) — nécessaire à la création d'un médecin. */
	private long creerSpecialite(String jeton) {
		var reponse = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(cleUnique("CardiologieDisp")),
						enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		try {
			return mapper.readTree(reponse.getBody()).get("id").longValue();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible", e);
		}
	}

	/** Jeton du médecin : connexion directe (compte non verrouillé). */
	private String jetonMedecin(long medecinId) {
		String email = jdbc.queryForObject(
				"SELECT email FROM utilisateur WHERE id = ?", String.class, medecinId);
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	private long ajoutePlage(String jeton, int jour, String debut, String fin) {
		var reponse = rest.postForEntity("/api/medecin/disponibilites",
				entete("""
						{"jourSemaine": %d, "heureDebut": "%s", "heureFin": "%s"}"""
						.formatted(jour, debut, fin),
						enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		try {
			return mapper.readTree(reponse.getBody()).get("id").longValue();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible", e);
		}
	}

	@Test
	void unMedecinDefinitSesPlagesAvecLesControlesRg08() {
		long specialiteId = creerSpecialite(jetonAdmin());
		long medecinId = creerMedecinDirect(specialiteId);
		String jeton = jetonMedecin(medecinId);

		// --- Ajout d'une plage valide (lundi matin).
		long plage = ajoutePlage(jeton, 1, "09:00", "10:30");

		// La plage apparaît dans la liste, triée.
		var liste = rest.exchange("/api/medecin/disponibilites", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(liste.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(liste.getBody()).contains("\"heureDebut\":\"09:00\"");

		// --- RG-08 : chevauchement le même jour refusé, avec la référence.
		var chevauche = rest.postForEntity("/api/medecin/disponibilites",
				entete("""
						{"jourSemaine": 1, "heureDebut": "10:00", "heureFin": "11:00"}""",
						enteteAutorisee(jeton)),
				String.class);
		assertThat(chevauche.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(chevauche.getBody()).contains("RG-08").contains("chevauche");

		// --- RG-08 : plages qui se touchent (10:30 fin / 10:30 début) : OK.
		ajoutePlage(jeton, 1, "10:30", "11:30");

		// --- RG-08 : même intervalle un autre jour : autorisé.
		ajoutePlage(jeton, 3, "10:00", "11:00");

		// --- RG-08 : plus courte qu'une consultation (30 min) refusée.
		var tropCourte = rest.postForEntity("/api/medecin/disponibilites",
				entete("""
						{"jourSemaine": 2, "heureDebut": "14:00", "heureFin": "14:20"}""",
						enteteAutorisee(jeton)),
				String.class);
		assertThat(tropCourte.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(tropCourte.getBody()).contains("RG-08").contains("30 minutes");

		// --- RG-08 : fin antérieure au début refusée.
		var inverse = rest.postForEntity("/api/medecin/disponibilites",
				entete("""
						{"jourSemaine": 2, "heureDebut": "16:00", "heureFin": "14:00"}""",
						enteteAutorisee(jeton)),
				String.class);
		assertThat(inverse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(inverse.getBody()).contains("RG-08");

		// --- Modification : la plage en cours d'édition s'exclut du contrôle
		// (elle garde sa voisine 10:30–11:30 : fin identique = contact, pas
		// chevauchement).
		var modifie = rest.exchange("/api/medecin/disponibilites/" + plage, HttpMethod.PUT,
				entete("""
						{"jourSemaine": 1, "heureDebut": "09:15", "heureFin": "10:30"}""",
						enteteAutorisee(jeton)),
				String.class);
		assertThat(modifie.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(modifie.getBody()).contains("09:15");

		// Mais elle ne peut pas être modifiée vers un chevauchement (avec la
		// voisine 10:30–11:30).
		var modifieChevauchante = rest.exchange("/api/medecin/disponibilites/" + plage,
				HttpMethod.PUT,
				entete("""
						{"jourSemaine": 1, "heureDebut": "10:30", "heureFin": "12:00"}""",
						enteteAutorisee(jeton)),
				String.class);
		assertThat(modifieChevauchante.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(modifieChevauchante.getBody()).contains("RG-08");

		// --- RG-09 : la suppression ne touche que la plage (aucune table de
		// rendez-vous n'existe en S3 : rien d'autre ne pourrait être atteint ;
		// le décompte « X rendez-vous » viendra en S4).
		var supprime = rest.exchange("/api/medecin/disponibilites/" + plage, HttpMethod.DELETE,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(supprime.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

		var apres = rest.exchange("/api/medecin/disponibilites", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(apres.getBody()).doesNotContain("\"id\":" + plage + ",");
		// Les deux autres plages du médecin sont toujours là.
		assertThat(apres.getBody()).contains("10:00");

		// Deuxième suppression : 404.
		var seconde = rest.exchange("/api/medecin/disponibilites/" + plage, HttpMethod.DELETE,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);
		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void unMedecinNeVoitNiNeToucheQueSesPropresPlages() {
		long specialiteId = creerSpecialite(jetonAdmin());
		long medecinA = creerMedecinDirect(specialiteId);
		long medecinB = creerMedecinDirect(specialiteId);
		String jetonA = jetonMedecin(medecinA);
		String jetonB = jetonMedecin(medecinB);

		long plageA = ajoutePlage(jetonA, 1, "09:00", "10:00");

		// Le médecin B ne voit que ses propres plages (liste vide).
		var listeB = rest.exchange("/api/medecin/disponibilites", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonB)), String.class);
		assertThat(listeB.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(listeB.getBody()).doesNotContain("\"heureDebut\":\"09:00\"");

		// RG-12 : modifier ou supprimer la plage d'autrui → 404, sans indice.
		var modifieAutrui = rest.exchange("/api/medecin/disponibilites/" + plageA, HttpMethod.PUT,
				entete("""
						{"jourSemaine": 2, "heureDebut": "09:00", "heureFin": "10:00"}""",
						enteteAutorisee(jetonB)),
				String.class);
		assertThat(modifieAutrui.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

		var supprimeAutrui = rest.exchange("/api/medecin/disponibilites/" + plageA,
				HttpMethod.DELETE, new HttpEntity<String>(enteteAutorisee(jetonB)),
				String.class);
		assertThat(supprimeAutrui.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

		// La plage d'A existe toujours.
		Integer compte = jdbc.queryForObject(
				"SELECT COUNT(*) FROM disponibilite WHERE id = ?", Integer.class, plageA);
		assertThat(compte).isEqualTo(1);

		// RG-12 : sans jeton → 401 ; jeton de patient → 403.
		var sansJeton = rest.exchange("/api/medecin/disponibilites", HttpMethod.GET,
				new HttpEntity<String>(new HttpHeaders()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		String emailPatient = cleUnique("disp-patient") + "@example.fr";
		var inscription = rest.postForEntity("/api/auth/inscription",
				entete("""
						{"nom": "Dupont", "prenom": "Marie", "telephone": "0612345678",
						 "email": "%s", "motDePasse": "motDePasse12345"}""".formatted(emailPatient),
						enteteJson()),
				String.class);
		assertThat(inscription.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		String jetonPatient = lire(inscription.getBody(), "token");

		var avecRolePatient = rest.exchange("/api/medecin/disponibilites", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonPatient)), String.class);
		assertThat(avecRolePatient.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
	}

	@Test
	void lesContraintesDeLaMigrationV4TranchentEnBase() {
		long specialiteId = creerSpecialite(jetonAdmin());
		long medecinId = creerMedecinDirect(specialiteId);

		// jour_semaine hors de [1, 7] : le CHECK de V4 refuse.
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO disponibilite (medecin_id, jour_semaine, heure_debut, heure_fin)
				VALUES (?, 0, '09:00', '10:00')""", medecinId))
				.isInstanceOf(DataIntegrityViolationException.class);

		// heure_fin <= heure_debut : le CHECK de V4 refuse.
		assertThatThrownBy(() -> jdbc.update("""
				INSERT INTO disponibilite (medecin_id, jour_semaine, heure_debut, heure_fin)
				VALUES (?, 1, '10:00', '10:00')""", medecinId))
				.isInstanceOf(DataIntegrityViolationException.class);

		// Rien n'est resté en base.
		Integer compte = jdbc.queryForObject(
				"SELECT COUNT(*) FROM disponibilite WHERE medecin_id = ?", Integer.class,
				medecinId);
		assertThat(compte).isZero();
	}
}
