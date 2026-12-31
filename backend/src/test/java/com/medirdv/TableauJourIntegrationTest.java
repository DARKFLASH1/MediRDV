package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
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
 * Tableau du jour du secrétariat (SE1) sur un vrai PostgreSQL (Testcontainers)
 * : les rendez-vous de <strong>tous</strong> les médecins y figurent, triés par
 * heure, tous statuts confondus (RG-12, RG-13), avec les filtres médecin et
 * statut, et la route reste interdite aux autres rôles.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TableauJourIntegrationTest {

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
		long id = insererCompte("tableau-medecin", "MEDECIN", "Benali", "Karim");
		String nomSpecialite = cleUnique("SpecialiteTableau");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nomSpecialite);
		long specialiteId = jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?",
				Long.class, nomSpecialite);
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		return id;
	}

	private long creerSecretaire() {
		return insererCompte("tableau-secretaire", "SECRETAIRE", "Roux", "Léa");
	}

	private long creerPatient(String nom, String prenom, String telephone) {
		long id = insererCompte("tableau-patient", "PATIENT", nom, prenom);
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

	private JsonNode tableau(String jeton, String requete) {
		var reponse = rest.exchange("/api/secretariat/rendez-vous" + requete, HttpMethod.GET,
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
	void leTableauMontreTousLesMedecinsTriesParHeureEtTousLesStatuts() {
		// Date fixe et lointaine : aucune autre classe de test n'y écrit, le
		// compte exact des rendez-vous reste stable.
		LocalDate jour = LocalDate.of(2030, 6, 15);
		long medecin1 = creerMedecin();
		long medecin2 = creerMedecin();
		long patient = creerPatient("Martin", "Claire", "0601020304");
		long patientAutre = creerPatient("Durand", "Paul", "0605060708");

		long rdv9h = insererRendezVous(medecin1, patient, jour, LocalTime.of(9, 0),
				"RESERVE", cleUnique("TableauMotif9h"));
		long rdv9h30 = insererRendezVous(medecin2, patientAutre, jour, LocalTime.of(9, 30),
				"ANNULE", cleUnique("TableauMotif9h30"));
		long rdv10h = insererRendezVous(medecin1, patient, jour, LocalTime.of(10, 0),
				"TERMINE", cleUnique("TableauMotif10h"));
		// Hors jour : ne doit pas apparaître.
		insererRendezVous(medecin1, patient, jour.plusDays(1), LocalTime.of(9, 0),
				"RESERVE", cleUnique("TableauMotifDemain"));

		JsonNode reponse = tableau(jeton(creerSecretaire()), "?date=" + jour);
		assertThat(reponse.get("fuseau").asString()).isEqualTo("Europe/Paris");
		assertThat(reponse.get("date").asString()).isEqualTo(jour.toString());
		var liste = reponse.get("rendezVous");
		assertThat(liste.size()).isEqualTo(3);
		assertThat(liste.get(0).get("id").longValue()).isEqualTo(rdv9h);
		assertThat(liste.get(1).get("id").longValue()).isEqualTo(rdv9h30);
		assertThat(liste.get(2).get("id").longValue()).isEqualTo(rdv10h);
		assertThat(liste.get(1).get("statut").asString()).isEqualTo("ANNULE");
		assertThat(liste.get(1).get("nomPatient").asString()).isEqualTo("Durand");
		assertThat(liste.get(1).get("telephonePatient").asString()).isEqualTo("0605060708");
		assertThat(reponse.toString()).doesNotContain("TableauMotifDemain");
		// Les comptes ne figurent jamais dans la réponse (RG-12).
		assertThat(reponse.toString()).doesNotContain("@");
	}

	@Test
	void sansDateLeTableauCouvreAujourdhuiDansLeFuseauDeLaClinique() {
		JsonNode reponse = tableau(jeton(creerSecretaire()), "");

		assertThat(reponse.get("date").asString()).isEqualTo(LocalDate.now(FUSEAU_CLINIQUE)
				.toString());
		assertThat(reponse.get("fuseau").asString()).isEqualTo("Europe/Paris");
	}

	@Test
	void lesFiltresMedecinEtStatutRestreignentLaListe() {
		// Jour propre à ce test : les autres classes écrivent ailleurs.
		LocalDate jour = LocalDate.of(2030, 6, 16);
		long medecin1 = creerMedecin();
		long medecin2 = creerMedecin();
		long patient = creerPatient("Martin", "Claire", "0601020304");

		insererRendezVous(medecin1, patient, jour, LocalTime.of(11, 0), "CONFIRME",
				cleUnique("TableauMotifConfirme"));
		insererRendezVous(medecin1, patient, jour, LocalTime.of(14, 0), "RESERVE",
				cleUnique("TableauMotifReserve"));
		insererRendezVous(medecin2, patient, jour, LocalTime.of(15, 0), "CONFIRME",
				cleUnique("TableauMotifAutreMedecin"));

		String jeton = jeton(creerSecretaire());
		String date = "?date=" + jour;

		JsonNode parMedecin = tableau(jeton, date + "&medecinId=" + medecin1);
		assertThat(parMedecin.get("rendezVous").size()).isEqualTo(2);

		JsonNode parStatut = tableau(jeton, date + "&statut=CONFIRME");
		assertThat(parStatut.get("rendezVous").size()).isEqualTo(2);
		for (JsonNode rdv : parStatut.get("rendezVous")) {
			assertThat(rdv.get("statut").asString()).isEqualTo("CONFIRME");
		}

		JsonNode croise = tableau(jeton, date + "&medecinId=" + medecin1 + "&statut=CONFIRME");
		assertThat(croise.get("rendezVous").size()).isEqualTo(1);
	}

	@Test
	void unMedecinInconnuEstRefuseEn404EtUnStatutInvalideEn400() {
		String jeton = jeton(creerSecretaire());

		var inconnu = rest.exchange("/api/secretariat/rendez-vous?medecinId=999999",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(inconnu.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

		var statut = rest.exchange("/api/secretariat/rendez-vous?statut=EN_COURS",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jeton)), String.class);
		assertThat(statut.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(statut.getBody()).contains("Statut invalide");
	}

	@Test
	void lesAutresRolesNePeuventPasOuvrirLeTableauDuJour() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire", "0600000000");

		for (String jeton : List.of(jeton(medecin), jeton(patient))) {
			var reponse = rest.exchange("/api/secretariat/rendez-vous", HttpMethod.GET,
					new HttpEntity<>(enteteAutorisee(jeton)), String.class);
			assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		}

		var sansJeton = rest.exchange("/api/secretariat/rendez-vous", HttpMethod.GET,
				new HttpEntity<>(enteteJson()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}
}
