package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Réservation pour un patient par le secrétariat (SE5, sprint S5) sur un
 * vrai PostgreSQL (Testcontainers) : recherche du patient par nom ou email
 * (point ouvert 3 : un patient sans compte n'est pas trouvé), création au
 * statut RESERVE historisée avec la secrétaire comme auteur (RG-16), refus
 * des créneaux pris (RG-01, RG-03) et des champs manquants (RG-14, RG-15),
 * et route réservée au secrétariat (RG-12).
 *
 * La base est partagée entre les tests : chaque compte, spécialité et motif
 * utilise un identifiant unique, et les dates sont prises une semaine plus
 * tard (toujours dans l'horizon de 56 jours et dans le futur).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservationPourPatientIntegrationTest {

	private static final ZoneId FUSEAU_CLINIQUE = ZoneId.of("Europe/Paris");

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

	/** Insère un compte du rôle donné ; renvoie son identifiant. */
	private long insererCompte(String prefixe, String role) {
		String email = cleUnique(prefixe) + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Test', 'Compte', ?, TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), role);
		return jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
	}

	/** Jeton d'un compte inséré en base (mot de passe toujours le même). */
	private String jetonDuCompte(long compteId) {
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, compteId);
		var reponse = rest.postForEntity("/api/auth/connexion",
				new HttpEntity<>("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	/** Crée un patient au nom unique, utilisable comme critère de recherche. */
	private long creerPatientAvecNom(String nom) {
		String email = cleUnique("secr-patient") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, ?, 'Recherche', 'PATIENT', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), nom);
		long id = jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, '0601020304')",
				id);
		return id;
	}

	private long creerSecretaire() {
		return insererCompte("secr-compte", "SECRETAIRE");
	}

	private long creerSpecialite() {
		String nom = cleUnique("SecrSpecialite");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nom);
		return jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?", Long.class, nom);
	}

	/** Crée un médecin actif et sa disponibilité locale de la semaine. */
	private long creerMedecinAvecPlage(LocalDate date, LocalTime debut, LocalTime fin) {
		long id = insererCompte("secr-medecin", "MEDECIN");
		long specialiteId = creerSpecialite();
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		jdbc.update("""
				INSERT INTO disponibilite (medecin_id, jour_semaine, heure_debut, heure_fin)
				VALUES (?, ?, ?, ?)""", id, date.getDayOfWeek().getValue(), debut, fin);
		return id;
	}

	/** Instant UTC d'un créneau local dans le fuseau de la clinique. */
	private static String instantUtc(LocalDate date, LocalTime heure) {
		return ZonedDateTime.of(date, heure, FUSEAU_CLINIQUE).toInstant().toString();
	}

	private static LocalDate prochainJourOuvre() {
		return LocalDate.now(FUSEAU_CLINIQUE).plusWeeks(1);
	}

	private ResponseEntity<String> reserverPourPatient(String jeton, long patientId,
			long medecinId, String debut, String motif) {
		String corps = """
				{"patientId": %d, "medecinId": %d, "debut": "%s", "motif": %s}""".formatted(
				patientId, medecinId, debut, motif == null ? "null" : "\"" + motif + "\"");
		var entetes = jeton == null ? enteteJson() : enteteAutorisee(jeton);
		return rest.exchange("/api/secretariat/rendez-vous", HttpMethod.POST,
				new HttpEntity<>(corps, entetes), String.class);
	}

	@Test
	void uneSecretaireReservePourUnPatientEtLaCreationEstHistoriciseeAvecSonIdentite() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatientAvecNom(cleUnique("SecrNom"));
		long secretaireId = creerSecretaire();
		String jeton = jetonDuCompte(secretaireId);
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var reponse = reserverPourPatient(jeton, patientId, medecinId, debut,
				"Douleur abdominale");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var corps = json(reponse.getBody());
		assertThat(corps.get("statut").asString()).isEqualTo("RESERVE");
		assertThat(corps.get("patientId").longValue()).isEqualTo(patientId);
		assertThat(corps.get("medecinId").longValue()).isEqualTo(medecinId);
		assertThat(corps.get("motif").asString()).isEqualTo("Douleur abdominale");
		long rendezVousId = corps.get("id").longValue();

		// RG-16 : la ligne de création porte la secrétaire comme auteur,
		// pas le patient.
		var historique = jdbc.queryForList("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ?""", rendezVousId);
		assertThat(historique).hasSize(1);
		assertThat(historique.get(0)).containsEntry("ancien_statut", null)
				.containsEntry("nouveau_statut", "RESERVE")
				.containsEntry("auteur_id", secretaireId);
	}

	@Test
	void lePatientEstTrouveParSonNomEtParSonEmail() {
		String nom = cleUnique("SecrNom");
		long patientId = creerPatientAvecNom(nom);
		String jeton = jetonDuCompte(creerSecretaire());

		var parNom = rest.exchange("/api/secretariat/patients?recherche=" + nom, HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(parNom.getStatusCode()).isEqualTo(HttpStatus.OK);
		var trouve = json(parNom.getBody());
		assertThat(trouve.isArray()).isTrue();
		assertThat(trouve.size()).isGreaterThanOrEqualTo(1);
		assertThat(trouve.get(0).get("id").longValue()).isEqualTo(patientId);
		assertThat(trouve.get(0).get("nom").asString()).isEqualTo(nom);
		// RG-12 : aucune donnée de compte dans la réponse.
		assertThat(parNom.getBody()).doesNotContain("motDePasse", "role", "actif");

		// Même recherche par email, insensible à la casse.
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, patientId);
		var parEmail = rest.exchange(
				"/api/secretariat/patients?recherche=" + email.toUpperCase(), HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(json(parEmail.getBody()).get(0).get("id").longValue()).isEqualTo(patientId);
	}

	@Test
	void unTermeDeRechercheTropCourtEstRefuseEn400() {
		String jeton = jetonDuCompte(creerSecretaire());

		var reponse = rest.exchange("/api/secretariat/patients?recherche=a", HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("au moins 2 caractères");
	}

	@Test
	void unPatientInconnuEstRefuseEn404() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		String jeton = jetonDuCompte(creerSecretaire());

		var reponse = reserverPourPatient(jeton, 999_999L, medecinId,
				instantUtc(date, LocalTime.of(9, 0)), "Contrôle");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(reponse.getBody()).contains("Patient introuvable");
	}

	@Test
	void unCreneauDejaPrisEstRefuseEn409() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientA = creerPatientAvecNom(cleUnique("SecrNom"));
		long patientB = creerPatientAvecNom(cleUnique("SecrNom"));
		String jeton = jetonDuCompte(creerSecretaire());
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var premier = reserverPourPatient(jeton, patientA, medecinId, debut, "Contrôle A");
		assertThat(premier.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// RG-01 : le créneau est déjà pris pour ce médecin.
		var second = reserverPourPatient(jeton, patientB, medecinId, debut, "Contrôle B");
		assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(second.getBody()).contains("RG-01");
	}

	@Test
	void unChevauchementAvecLePatientEstRefuseEn409() {
		LocalDate date = prochainJourOuvre();
		long medecinA = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long medecinB = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatientAvecNom(cleUnique("SecrNom"));
		String jeton = jetonDuCompte(creerSecretaire());
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var premier = reserverPourPatient(jeton, patientId, medecinA, debut, "Contrôle A");
		assertThat(premier.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// RG-03 : le patient a déjà un rendez-vous actif sur ce créneau,
		// chez un autre médecin.
		var second = reserverPourPatient(jeton, patientId, medecinB, debut, "Contrôle B");
		assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(second.getBody()).contains("RG-03");
	}

	@Test
	void unMotifVideEstRefuseEn400() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatientAvecNom(cleUnique("SecrNom"));
		String jeton = jetonDuCompte(creerSecretaire());

		var reponse = reserverPourPatient(jeton, patientId, medecinId,
				instantUtc(date, LocalTime.of(9, 0)), "   ");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("motif");
	}

	@Test
	void lesAutresRolesNePeuventPasReserverNiRechercher() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatientAvecNom(cleUnique("SecrNom"));
		String debut = instantUtc(date, LocalTime.of(9, 0));

		for (String role : List.of("MEDECIN", "PATIENT")) {
			String jeton = jetonDuCompte(insererCompte("secr-autre", role));

			assertThat(reserverPourPatient(jeton, patientId, medecinId, debut, "Contrôle")
					.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
			assertThat(rest.exchange("/api/secretariat/patients?recherche=Secr", HttpMethod.GET,
					new HttpEntity<>(enteteAutorisee(jeton)), String.class).getStatusCode())
					.isEqualTo(HttpStatus.FORBIDDEN);
		}

		// Sans jeton : 401 sur les deux routes.
		assertThat(reserverPourPatient(null, patientId, medecinId, debut, "Contrôle")
				.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		var sansJeton = rest.exchange("/api/secretariat/patients?recherche=Secr",
				HttpMethod.GET, new HttpEntity<>(enteteJson()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}
}
