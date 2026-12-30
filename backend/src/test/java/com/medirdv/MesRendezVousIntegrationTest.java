package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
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
 * Consultation de ses rendez-vous par le patient (P7, sprint S4) sur un vrai
 * PostgreSQL (Testcontainers) : deux sections à venir / passés, fuseau de la
 * clinique (RG-13), contenu complet (médecin, spécialité, date UTC, motif,
 * statut) et cloisonnement entre patients (RG-12).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MesRendezVousIntegrationTest {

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

	private long insererCompte(String prefixe, String role) {
		String email = cleUnique(prefixe) + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Test', 'Compte', ?, TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), role);
		return jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
	}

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

	private long creerPatient() {
		long id = insererCompte("mes-patient", "PATIENT");
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, '0600000000')",
				id);
		return id;
	}

	private long creerMedecinAvecPlage(LocalDate date, String prefixeSpecialite) {
		long id = insererCompte("mes-medecin", "MEDECIN");
		String nomSpecialite = cleUnique(prefixeSpecialite);
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nomSpecialite);
		long specialiteId = jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?",
				Long.class, nomSpecialite);
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		jdbc.update("""
				INSERT INTO disponibilite (medecin_id, jour_semaine, heure_debut, heure_fin)
				VALUES (?, ?, '09:00', '10:00')""", id,
				date.getDayOfWeek().getValue());
		return id;
	}

	private static String instantUtc(LocalDate date, LocalTime heure) {
		return ZonedDateTime.of(date, heure, FUSEAU_CLINIQUE).toInstant().toString();
	}

	private static LocalDate prochainJourOuvre() {
		return LocalDate.now(FUSEAU_CLINIQUE).plusWeeks(1);
	}

	private long reserver(String jetonPatient, long medecinId, String debut) {
		String corps = """
				{"medecinId": %d, "debut": "%s", "motif": "Consultation de contrôle"}"""
				.formatted(medecinId, debut);
		var reponse = rest.exchange("/api/rendez-vous", HttpMethod.POST,
				new HttpEntity<>(corps, enteteAutorisee(jetonPatient)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return json(reponse.getBody()).get("id").longValue();
	}

	private void annuler(String jeton, long rdvId) {
		var reponse = rest.exchange("/api/rendez-vous/" + rdvId, HttpMethod.DELETE,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
	}

	private org.springframework.http.ResponseEntity<String> consulterListe(String jeton) {
		return rest.exchange("/api/rendez-vous", HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
	}

	private org.springframework.http.ResponseEntity<String> consulter(String jeton, long rdvId) {
		return rest.exchange("/api/rendez-vous/" + rdvId, HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
	}

	@Test
	void unPatientVoitSesRendezVousEnDeuxSectionsAvecLeFuseauEtSonProprePerimetre() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, "SpecialiteMes");
		long patientId = creerPatient();
		String jeton = jetonDuCompte(patientId);
		String debut09 = instantUtc(date, LocalTime.of(9, 0));
		String debut0930 = instantUtc(date, LocalTime.of(9, 30));
		long rdvAVenir = reserver(jeton, medecinId, debut09);
		long rdvAnnule = reserver(jeton, medecinId, debut0930);
		annuler(jeton, rdvAnnule);

		// Rendez-vous passé déjà terminé, inséré directement en base.
		Instant passe = Instant.now().minus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		String motifPasse = cleUnique("MotifPasse");
		jdbc.update("""
				INSERT INTO rendez_vous (medecin_id, patient_id, debut, fin, statut, motif)
				VALUES (?, ?, ?, ?, 'TERMINE', ?)""",
				medecinId, patientId, Timestamp.from(passe),
				Timestamp.from(passe.plus(30, ChronoUnit.MINUTES)), motifPasse);
		long rdvPasse = jdbc.queryForObject(
				"SELECT id FROM rendez_vous WHERE motif = ?", Long.class, motifPasse);

		// Rendez-vous d'un autre patient, chez un autre médecin.
		long patient2 = creerPatient();
		String jeton2 = jetonDuCompte(patient2);
		long medecin2 = creerMedecinAvecPlage(date, "SpecialiteAutre");
		long rdvAutrePatient = reserver(jeton2, medecin2, debut09);

		var reponse = consulterListe(jeton);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode corps = json(reponse.getBody());
		assertThat(corps.get("fuseau").asString()).isEqualTo("Europe/Paris");

		// À venir : uniquement le rendez-vous non annulé du patient, avec
		// médecin, spécialité, horaire UTC, motif et statut.
		JsonNode aVenir = corps.get("aVenir");
		assertThat(aVenir.size()).isEqualTo(1);
		assertThat(aVenir.get(0).get("id").longValue()).isEqualTo(rdvAVenir);
		assertThat(aVenir.get(0).get("nomMedecin").asString()).isEqualTo("Test");
		assertThat(aVenir.get(0).get("prenomMedecin").asString()).isEqualTo("Compte");
		assertThat(aVenir.get(0).get("specialite").asString()).startsWith("SpecialiteMes");
		assertThat(aVenir.get(0).get("debut").asString()).isEqualTo(debut09);
		assertThat(aVenir.get(0).get("motif").asString()).isEqualTo("Consultation de contrôle");
		assertThat(aVenir.get(0).get("statut").asString()).isEqualTo("RESERVE");

		// Passés : l'annulation future est classée dans les passés, avec le
		// rendez-vous TERMINE ; du plus récent au plus ancien (par début).
		JsonNode passes = corps.get("passes");
		assertThat(passes.size()).isEqualTo(2);
		assertThat(passes.get(0).get("id").longValue()).isEqualTo(rdvAnnule);
		assertThat(passes.get(0).get("statut").asString()).isEqualTo("ANNULE");
		assertThat(passes.get(1).get("id").longValue()).isEqualTo(rdvPasse);
		assertThat(passes.get(1).get("statut").asString()).isEqualTo("TERMINE");
		assertThat(passes.get(1).get("motif").asString()).isEqualTo(motifPasse);

		// RG-12 : la liste ne contient jamais le rendez-vous d'un autre patient.
		assertThat(reponse.getBody()).doesNotContain("\"id\":" + rdvAutrePatient + ",");
	}

	@Test
	void unPatientConsulteUnDeSesRendezVousMaisPasCeluiDUnAutrePatient() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date, "SpecialiteConsult");
		long patient1 = creerPatient();
		long patient2 = creerPatient();
		String jeton1 = jetonDuCompte(patient1);
		String jeton2 = jetonDuCompte(patient2);
		long rdvPatient2 = reserver(jeton2, medecinId,
				instantUtc(date, LocalTime.of(9, 0)));

		var autorise = consulter(jeton2, rdvPatient2);
		assertThat(autorise.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(json(autorise.getBody()).get("id").longValue()).isEqualTo(rdvPatient2);

		// RG-12 : le rendez-vous d'un autre patient est refusé (404), sans
		// révéler son existence.
		var refuse = consulter(jeton1, rdvPatient2);
		assertThat(refuse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(json(refuse.getBody()).get("message").asString())
				.isEqualTo("Rendez-vous introuvable");
	}
}
