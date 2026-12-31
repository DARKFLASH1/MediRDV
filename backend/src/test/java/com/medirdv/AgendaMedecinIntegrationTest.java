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
 * Agenda du médecin (M2, sprint S5) sur un vrai PostgreSQL (Testcontainers) :
 * seuls les rendez-vous actifs du médecin du jeton sont renvoyés (RG-12), un
 * annulé n'occupe pas de créneau, les vues jour et semaine utilisent les
 * bornes locales de la clinique (RG-13) et les rendez-vous sont triés.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AgendaMedecinIntegrationTest {

	private static final ZoneId FUSEAU_CLINIQUE = ZoneId.of("Europe/Paris");
	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	@Autowired
	private ObjectMapper mapper;

	private static String cleUnique(String prefixe) {
		return prefixe + COMPTEUR.incrementAndGet();
	}

	private long insererCompte(String prefixe, String role, String nom, String prenom) {
		String email = cleUnique(prefixe) + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, ?, ?, ?, TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"), nom, prenom, role);
		return jdbc.queryForObject("SELECT id FROM utilisateur WHERE lower(email) = ?",
				Long.class, email);
	}

	private String jeton(long compteId) {
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, compteId);
		var reponse = rest.postForEntity("/api/auth/connexion",
				new HttpEntity<>("""
						{"email": "%s", "motDePasse": "motDePasse12345"}""".formatted(email),
						enteteJson()), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return lire(reponse.getBody(), "token");
	}

	private long creerMedecin() {
		long id = insererCompte("agenda-medecin", "MEDECIN", "Benali", "Karim");
		String nomSpecialite = cleUnique("SpecialiteAgenda");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nomSpecialite);
		long specialiteId = jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?",
				Long.class, nomSpecialite);
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		return id;
	}

	private long creerPatient(String nom, String prenom, String telephone) {
		long id = insererCompte("agenda-patient", "PATIENT", nom, prenom);
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, ?)", id,
				telephone);
		return id;
	}

	private long insererRendezVous(long medecinId, long patientId, LocalDate date,
			LocalTime heure, String statut, String motif) {
		Instant debut = ZonedDateTime.of(date, heure, FUSEAU_CLINIQUE).toInstant();
		jdbc.update("""
				INSERT INTO rendez_vous (medecin_id, patient_id, debut, fin, statut, motif)
				VALUES (?, ?, ?, ?, ?, ?)""",
				medecinId, patientId, Timestamp.from(debut),
				Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)), statut, motif);
		return jdbc.queryForObject("SELECT id FROM rendez_vous WHERE motif = ?", Long.class,
				motif);
	}

	private JsonNode agenda(String jeton, String date, String vue) {
		var reponse = rest.exchange(
				"/api/medecin/agenda?date=" + date + "&vue=" + vue, HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		try {
			return mapper.readTree(reponse.getBody());
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible", e);
		}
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

	@Test
	void lagendaNeMontreQueLesRendezVousActifsDuMedecinConnecteParJourEtParSemaine() {
		// Un mercredi de référence, assez loin pour ne dépendre d'aucune donnée existante.
		LocalDate mercredi = LocalDate.now(FUSEAU_CLINIQUE).plusWeeks(3)
				.with(java.time.DayOfWeek.WEDNESDAY);
		long medecin1 = creerMedecin();
		long medecin2 = creerMedecin();
		long patient = creerPatient("Martin", "Claire", "0601020304");
		long patientAutre = creerPatient("Durand", "Paul", "0605060708");

		long rdv10h = insererRendezVous(medecin1, patient, mercredi, LocalTime.of(10, 0),
				"RESERVE", cleUnique("AgendaMotif10h"));
		long rdv9h = insererRendezVous(medecin1, patientAutre, mercredi, LocalTime.of(9, 0),
				"CONFIRME", cleUnique("AgendaMotif9h"));
		insererRendezVous(medecin1, patient, mercredi, LocalTime.of(11, 0), "ANNULE",
				cleUnique("AgendaMotifAnnule"));
		insererRendezVous(medecin1, patient, mercredi.plusDays(1), LocalTime.of(9, 0),
				"ARRIVE", cleUnique("AgendaMotifJeudi"));
		long rdvAutreMedecin = insererRendezVous(medecin2, patient, mercredi,
				LocalTime.of(9, 30), "RESERVE", cleUnique("AgendaMotifAutreMedecin"));

		String jeton = jeton(medecin1);

		// Vue jour : les deux rendez-vous actifs du médecin, triés par heure,
		// sans l'annulé ni celui de l'autre médecin (RG-12).
		JsonNode jour = agenda(jeton, mercredi.toString(), "JOUR");
		assertThat(jour.get("fuseau").asString()).isEqualTo("Europe/Paris");
		assertThat(jour.get("dateDebut").asString()).isEqualTo(mercredi.toString());
		assertThat(jour.get("dateFin").asString()).isEqualTo(mercredi.toString());
		var listeJour = jour.get("rendezVous");
		assertThat(listeJour.size()).isEqualTo(2);
		assertThat(listeJour.get(0).get("id").longValue()).isEqualTo(rdv9h);
		assertThat(listeJour.get(1).get("id").longValue()).isEqualTo(rdv10h);
		assertThat(listeJour.get(0).get("nomPatient").asString()).isEqualTo("Durand");
		assertThat(listeJour.get(0).get("telephonePatient").asString()).isEqualTo("0605060708");
		assertThat(listeJour.get(0).get("statut").asString()).isEqualTo("CONFIRME");
		assertThat(listeJour.get(0).get("motif").asString()).startsWith("AgendaMotif9h");
		assertThat(listeJour.get(0).get("debut").asString()).isEqualTo(
				ZonedDateTime.of(mercredi, LocalTime.of(9, 0), FUSEAU_CLINIQUE).toInstant()
						.toString());

		// Vue semaine : ajoute le jeudi ARRIVE, toujours sans l'annulé ni
		// l'autre médecin.
		JsonNode semaine = agenda(jeton, mercredi.toString(), "SEMAINE");
		assertThat(semaine.get("dateDebut").asString())
				.isEqualTo(mercredi.minusDays(2).toString());
		assertThat(semaine.get("dateFin").asString())
				.isEqualTo(mercredi.plusDays(4).toString());
		var listeSemaine = semaine.get("rendezVous");
		assertThat(listeSemaine.size()).isEqualTo(3);
		assertThat(listeSemaine.get(2).get("statut").asString()).isEqualTo("ARRIVE");
		assertThat(semaine.toString()).doesNotContain("\"id\":" + rdvAutreMedecin + ",");
		assertThat(semaine.toString()).doesNotContain("AgendaMotifAnnule");
		assertThat(semaine.toString()).doesNotContain("AgendaMotifAutreMedecin");
	}

	@Test
	void unPatientNePeutPasAppelerLAgendaMedecin() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire", "0600000000");
		var reponse = rest.exchange("/api/medecin/agenda", HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton(patient))), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(medecin).isPositive();
	}

	@Test
	void uneDateInvalideEstRefuseeEn400() {
		long medecin = creerMedecin();
		var reponse = rest.exchange("/api/medecin/agenda?date=2027-13-40", HttpMethod.GET,
				new HttpEntity<>(enteteAutorisee(jeton(medecin))), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("AAAA-MM-JJ");
	}
}
