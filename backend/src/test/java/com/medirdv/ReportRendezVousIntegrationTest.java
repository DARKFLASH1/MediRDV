package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
 * Report d'un rendez-vous par le patient (P6, sprint S4) sur un vrai
 * PostgreSQL (Testcontainers) : RG-06 (annulation de l'ancien et création du
 * nouveau dans une seule transaction, ancien inchangé en cas d'échec),
 * RG-02 (délai de 2 h), RG-04, RG-16 (historique) et RG-12 (rendez-vous
 * d'autrui).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReportRendezVousIntegrationTest {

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
		long id = insererCompte("rep-patient", "PATIENT");
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, '0600000000')",
				id);
		return id;
	}

	private long creerMedecinAvecPlage(LocalDate date) {
		long id = insererCompte("rep-medecin", "MEDECIN");
		String nomSpecialite = cleUnique("SpecialiteRep");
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

	private org.springframework.http.ResponseEntity<String> reporter(String jeton, long rdvId,
			long medecinId, String debut) {
		String corps = """
				{"medecinId": %d, "debut": "%s"}""".formatted(medecinId, debut);
		return rest.exchange("/api/rendez-vous/" + rdvId + "/report", HttpMethod.POST,
				new HttpEntity<>(corps, enteteAutorisee(jeton)), String.class);
	}

	@Test
	void unPatientReporteSonRendezVousLAncienEstAnnuleLeNouveauCreeEtToutEstHistoricise() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);
		String ancienDebut = instantUtc(date, LocalTime.of(9, 0));
		String nouveauDebut = instantUtc(date, LocalTime.of(9, 30));
		long ancienId = reserver(jetonPatient, medecinId, ancienDebut);

		var reponse = reporter(jetonPatient, ancienId, medecinId, nouveauDebut);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var corps = json(reponse.getBody());
		long nouveauId = corps.get("id").longValue();
		assertThat(nouveauId).isNotEqualTo(ancienId);
		assertThat(corps.get("statut").asString()).isEqualTo("RESERVE");
		assertThat(corps.get("debut").asString()).isEqualTo(nouveauDebut);
		assertThat(corps.get("motif").asString()).isEqualTo("Consultation de contrôle");

		// RG-06 : l'ancien est annulé, le nouveau est actif.
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, ancienId)).isEqualTo("ANNULE");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, nouveauId)).isEqualTo("RESERVE");
		assertThat(jdbc.queryForObject("SELECT patient_id FROM rendez_vous WHERE id = ?",
				Long.class, nouveauId)).isEqualTo(patientId);

		// RG-16 : annulation de l'ancien (RESERVE → ANNULE) et création du
		// nouveau (null → RESERVE), toutes deux par le patient.
		var historiqueAncien = jdbc.queryForList("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id""", ancienId);
		assertThat(historiqueAncien).hasSize(2);
		assertThat(historiqueAncien.get(1).get("ancien_statut")).isEqualTo("RESERVE");
		assertThat(historiqueAncien.get(1).get("nouveau_statut")).isEqualTo("ANNULE");
		assertThat(historiqueAncien.get(1).get("auteur_id")).isEqualTo(patientId);
		var historiqueNouveau = jdbc.queryForList("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id""", nouveauId);
		assertThat(historiqueNouveau).hasSize(1);
		assertThat(historiqueNouveau.get(0).get("ancien_statut")).isNull();
		assertThat(historiqueNouveau.get(0).get("nouveau_statut")).isEqualTo("RESERVE");
		assertThat(historiqueNouveau.get(0).get("auteur_id")).isEqualTo(patientId);

		// Le créneau libéré réapparaît dans les créneaux libres du jour, le
		// nouveau est occupé (les autres semaines gardent leurs propres créneaux).
		var creneaux = rest.exchange("/api/medecins/" + medecinId + "/creneaux",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jetonPatient)), String.class);
		assertThat(creneaux.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode jour = null;
		for (JsonNode candidat : json(creneaux.getBody()).get("jours")) {
			if (date.toString().equals(candidat.get("date").asString())) {
				jour = candidat;
			}
		}
		assertThat(jour).isNotNull();
		var debutsDuJour = new java.util.ArrayList<String>();
		for (JsonNode creneau : jour.get("creneaux")) {
			debutsDuJour.add(creneau.get("debut").asString());
		}
		assertThat(debutsDuJour).contains(ancienDebut).doesNotContain(nouveauDebut);
	}

	@Test
	void unReportSurUnCreneauPrisEchoueEtLAncienRendezVousResteInchange() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patient1 = creerPatient();
		long patient2 = creerPatient();
		String jeton1 = jetonDuCompte(patient1);
		String jeton2 = jetonDuCompte(patient2);
		String debutAncien = instantUtc(date, LocalTime.of(9, 0));
		String debutPris = instantUtc(date, LocalTime.of(9, 30));
		long ancienId = reserver(jeton1, medecinId, debutAncien);
		long rdvPrisId = reserver(jeton2, medecinId, debutPris);

		var reponse = reporter(jeton1, ancienId, medecinId, debutPris);

		// RG-06 : transaction annulée, l'ancien reste RESERVE et intact.
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(json(reponse.getBody()).get("code").asString()).isEqualTo("RG-01");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, ancienId)).isEqualTo("RESERVE");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, rdvPrisId)).isEqualTo("RESERVE");
		Integer lignesHistorique = jdbc.queryForObject(
				"SELECT COUNT(*) FROM historique_statut WHERE rendez_vous_id = ?",
				Integer.class, ancienId);
		assertThat(lignesHistorique).isEqualTo(1);
	}

	@Test
	void unReportVersUnCreneauInvalideEchoueEtNeLaissePasLAncienAnnule() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patientId = creerPatient();
		String jeton = jetonDuCompte(patientId);
		String debutAncien = instantUtc(date, LocalTime.of(9, 0));
		long ancienId = reserver(jeton, medecinId, debutAncien);
		// 09:15 n'est pas aligné sur les créneaux de 30 min : RG-15.
		String debutInvalide = instantUtc(date, LocalTime.of(9, 15));

		var reponse = reporter(jeton, ancienId, medecinId, debutInvalide);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(reponse.getBody()).get("code").asString()).isEqualTo("RG-15");
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, ancienId)).isEqualTo("RESERVE");
		Integer lignesHistorique = jdbc.queryForObject(
				"SELECT COUNT(*) FROM historique_statut WHERE rendez_vous_id = ?",
				Integer.class, ancienId);
		assertThat(lignesHistorique).isEqualTo(1);
	}

	@Test
	void unPatientNePeutPasReporterLeRendezVousDUnAutrePatient() {
		LocalDate date = prochainJourOuvre();
		long medecinId = creerMedecinAvecPlage(date);
		long patient1 = creerPatient();
		long patient2 = creerPatient();
		String jeton1 = jetonDuCompte(patient1);
		String jeton2 = jetonDuCompte(patient2);
		long ancienId = reserver(jeton1, medecinId,
				instantUtc(date, LocalTime.of(9, 0)));

		var reponse = reporter(jeton2, ancienId, medecinId,
				instantUtc(date, LocalTime.of(9, 30)));

		// RG-12 : rendez-vous d'autrui traité comme introuvable.
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(jdbc.queryForObject("SELECT statut FROM rendez_vous WHERE id = ?",
				String.class, ancienId)).isEqualTo("RESERVE");
	}
}
