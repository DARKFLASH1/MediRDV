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
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Clôture d'une consultation (M3, sprint S5) sur un vrai PostgreSQL
 * (Testcontainers) : ARRIVE → TERMINE avec historisation (RG-04, RG-16),
 * refus des autres statuts, refus du rendez-vous d'un autre médecin en 404
 * (RG-12) et refus des non-médecins (RG-12).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClotureConsultationIntegrationTest {

	private static final ZoneId FUSEAU_CLINIQUE = ZoneId.of("Europe/Paris");
	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	@Autowired
	private tools.jackson.databind.ObjectMapper mapper;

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
		long id = insererCompte("cloture-medecin", "MEDECIN", "Benali", "Karim");
		String nomSpecialite = cleUnique("SpecialiteCloture");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nomSpecialite);
		long specialiteId = jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?",
				Long.class, nomSpecialite);
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		// PK partagée (MapsId) : l'id du médecin est celui du compte.
		return id;
	}

	private long creerPatient(String nom, String prenom) {
		long id = insererCompte("cloture-patient", "PATIENT", nom, prenom);
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, ?)", id,
				"0601020304");
		return id;
	}

	private long insererRendezVous(long medecinId, long patientId, String statut, String motif) {
		// Une date future arbitraire : la clôture (M3) ne dépend pas du temps.
		LocalDate date = LocalDate.now(FUSEAU_CLINIQUE).plusWeeks(2);
		Instant debut = ZonedDateTime.of(date, LocalTime.of(10, 0), FUSEAU_CLINIQUE).toInstant();
		jdbc.update("""
				INSERT INTO rendez_vous (medecin_id, patient_id, debut, fin, statut, motif)
				VALUES (?, ?, ?, ?, ?, ?)""",
				medecinId, patientId, Timestamp.from(debut),
				Timestamp.from(debut.plus(30, ChronoUnit.MINUTES)), statut, motif);
		return jdbc.queryForObject("SELECT id FROM rendez_vous WHERE motif = ?", Long.class,
				motif);
	}

	private ResponseEntity<String> terminer(String jeton, long rdvId) {
		return rest.exchange("/api/medecin/rendez-vous/" + rdvId + "/terminer", HttpMethod.POST,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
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

	private String statutEnBase(long rdvId) {
		return jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?", String.class,
				rdvId);
	}

	@Test
	void unMedecinClotureSonRendezVousArriveEtLeChangeEstHistorise() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, "ARRIVE", cleUnique("ClotureMotifCloture"));

		var reponse = terminer(jeton(medecin), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(reponse.getBody()).contains("\"statut\":\"TERMINE\"");
		assertThat(statutEnBase(rdv)).isEqualTo("TERMINE");

		// RG-16 : la dernière ligne d'historique est ARRIVE → TERMINE, écrite
		// par le médecin (compte = profil, PK partagée).
		var ligne = jdbc.queryForMap("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id DESC LIMIT 1""",
				rdv);
		assertThat(ligne.get("ancien_statut")).isEqualTo("ARRIVE");
		assertThat(ligne.get("nouveau_statut")).isEqualTo("TERMINE");
		assertThat(((Number) ligne.get("auteur_id")).longValue()).isEqualTo(medecin);
	}

	@Test
	void unRendezVousQuiNestPasArriveResteInchangeEtEstRefuse() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, "CONFIRME", cleUnique("ClotureMotifConfirme"));

		var reponse = terminer(jeton(medecin), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-04");
		assertThat(statutEnBase(rdv)).isEqualTo("CONFIRME");
		// Aucune ligne d'historique ajoutée.
		Integer lignes = jdbc.queryForObject(
				"SELECT COUNT(*) FROM historique_statut WHERE rendez_vous_id = ?", Integer.class,
				rdv);
		assertThat(lignes).isZero();
	}

	@Test
	void leRendezVousDunAutreMedecinEstRefuseEn404() {
		long medecin1 = creerMedecin();
		long medecin2 = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin2, patient, "ARRIVE", cleUnique("ClotureMotifAutreMedecin"));

		var reponse = terminer(jeton(medecin1), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(statutEnBase(rdv)).isEqualTo("ARRIVE");
	}

	@Test
	void unPatientNePeutPasCloturerUneConsultation() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, "ARRIVE", cleUnique("ClotureMotifPatient"));

		var reponse = terminer(jeton(patient), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(statutEnBase(rdv)).isEqualTo("ARRIVE");
	}
}
