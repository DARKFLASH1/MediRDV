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
 * Annulation d'un rendez-vous par le patient (P5, sprint S4) sur un vrai
 * PostgreSQL (Testcontainers) : statut ANNULE, créneau libéré (RG-05),
 * historique complet (RG-16), refus du délai de 2 h (RG-02), refus des
 * transitions interdites (RG-04) et protection des rendez-vous d'autrui
 * (RG-12).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AnnulationRendezVousIntegrationTest {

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
		long id = insererCompte("ann-patient", "PATIENT");
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, '0600000000')",
				id);
		return id;
	}

	private long creerMedecinAvecPlage(LocalDate date) {
		long id = insererCompte("ann-medecin", "MEDECIN");
		String nomSpecialite = cleUnique("SpecialiteAnn");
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

	private org.springframework.http.ResponseEntity<String> annuler(String jeton, long rdvId) {
		return rest.exchange("/api/rendez-vous/" + rdvId, HttpMethod.DELETE,
				new HttpEntity<>(enteteAutorisee(jeton)), String.class);
	}

	@Test
	void unPatientAnnuleSonRendezVousLeCreneauRedevientLibreEtLAnnulationEstHistoricisee() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);
		String debut = instantUtc(date, LocalTime.of(9, 0));
		long rdvId = reserver(jetonPatient, medecinId, debut);

		var reponse = annuler(jetonPatient, rdvId);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(json(reponse.getBody()).get("statut").asString()).isEqualTo("ANNULE");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, rdvId)).isEqualTo("ANNULE");

		// RG-16 : création puis annulation, toutes deux tracées, auteur patient.
		var historique = jdbc.queryForList("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id""", rdvId);
		assertThat(historique).hasSize(2);
		assertThat(historique.get(0).get("ancien_statut")).isNull();
		assertThat(historique.get(0).get("nouveau_statut")).isEqualTo("RESERVE");
		assertThat(historique.get(0).get("auteur_id")).isEqualTo(patientId);
		assertThat(historique.get(1).get("ancien_statut")).isEqualTo("RESERVE");
		assertThat(historique.get(1).get("nouveau_statut")).isEqualTo("ANNULE");
		assertThat(historique.get(1).get("auteur_id")).isEqualTo(patientId);

		// RG-05 : le créneau libéré réapparaît dans les créneaux libres.
		var creneaux = rest.exchange("/api/medecins/" + medecinId + "/creneaux",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jetonPatient)), String.class);
		assertThat(creneaux.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(creneaux.getBody()).contains(debut);

		// RG-04 : un rendez-vous déjà annulé ne peut plus l'être.
		var seconde = annuler(jetonPatient, rdvId);
		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(seconde.getBody()).get("code").asString()).isEqualTo("RG-04");
	}

	@Test
	void unPatientNePeutPasAnnulerLeRendezVousDUnAutrePatient() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patient1 = creerPatient();
		long patient2 = creerPatient();
		String jetonPatient1 = jetonDuCompte(patient1);
		String jetonPatient2 = jetonDuCompte(patient2);
		String debut = instantUtc(date, LocalTime.of(9, 0));
		long rdvId = reserver(jetonPatient1, medecinId, debut);

		var reponse = annuler(jetonPatient2, rdvId);

		// RG-12 : le rendez-vous d'autrui est introuvable pour ce patient.
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, rdvId)).isEqualTo("RESERVE");
		Integer lignesHistorique = jdbc.queryForObject(
				"SELECT COUNT(*) FROM historique_statut WHERE rendez_vous_id = ?",
				Integer.class, rdvId);
		assertThat(lignesHistorique).isEqualTo(1);
	}

	@Test
	void uneAnnulationAMoinsDeDeuxHeuresDuDebutEstRefuseeAvecRG02() {
		long medecinId = creerMedecinAvecPlage(prochainJourOuvre());
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);
		Instant debut = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
		Instant fin = debut.plus(30, ChronoUnit.MINUTES);
		String motif = cleUnique("Motif");
		jdbc.update("""
				INSERT INTO rendez_vous
					(medecin_id, patient_id, debut, fin, statut, motif)
				VALUES (?, ?, ?, ?, 'RESERVE', ?)""",
				medecinId, patientId, Timestamp.from(debut), Timestamp.from(fin), motif);
		long rdvId = jdbc.queryForObject("SELECT id FROM rendez_vous WHERE motif = ?",
				Long.class, motif);

		var reponse = annuler(jetonPatient, rdvId);

		// RG-02 : message citant la règle des 2 h.
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		var erreur = json(reponse.getBody());
		assertThat(erreur.get("code").asString()).isEqualTo("RG-02");
		assertThat(erreur.get("message").asString()).contains("2 h");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, rdvId)).isEqualTo("RESERVE");
	}
}
