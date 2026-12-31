package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import tools.jackson.databind.ObjectMapper;

/**
 * Marquage des statuts par le secrétariat (SE2, SE3 et SE4) sur un vrai
 * PostgreSQL (Testcontainers) : RESERVE ou CONFIRME → ARRIVE le jour même,
 * → ABSENT le jour même après l'heure de début (RG-04, RG-07), puis
 * confirmation, clôture et annulation y compris à moins de 2 h (RG-04,
 * RG-02), historisation avec le secrétaire comme auteur (RG-16), refus des
 * transitions hors cycle de vie, et route réservée au secrétariat (RG-12).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MarquageStatutIntegrationTest {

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
		long id = insererCompte("marquage-medecin", "MEDECIN", "Benali", "Karim");
		String nomSpecialite = cleUnique("SpecialiteMarquage");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nomSpecialite);
		long specialiteId = jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?",
				Long.class, nomSpecialite);
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		return id;
	}

	private long creerSecretaire() {
		return insererCompte("marquage-secretaire", "SECRETAIRE", "Roux", "Léa");
	}

	private long creerPatient(String nom, String prenom) {
		long id = insererCompte("marquage-patient", "PATIENT", nom, prenom);
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, ?)", id,
				"0601020304");
		return id;
	}

	private long insererRendezVous(long medecinId, long patientId, LocalDate date,
			String statut, String motif) {
		return insererRendezVous(medecinId, patientId, date, LocalTime.of(10, 0), statut,
				motif);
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

	private ResponseEntity<String> marquerArrive(String jeton, long rdvId) {
		return rest.exchange("/api/secretariat/rendez-vous/" + rdvId + "/arrivee",
				HttpMethod.POST, new HttpEntity<>(enteteAutorisee(jeton)), String.class);
	}

	private ResponseEntity<String> marquerAbsent(String jeton, long rdvId) {
		return rest.exchange("/api/secretariat/rendez-vous/" + rdvId + "/absence",
				HttpMethod.POST, new HttpEntity<>(enteteAutorisee(jeton)), String.class);
	}

	private ResponseEntity<String> changerStatut(String jeton, long rdvId, String statut) {
		var entetes = enteteAutorisee(jeton);
		entetes.setContentType(MediaType.APPLICATION_JSON);
		return rest.exchange("/api/secretariat/rendez-vous/" + rdvId + "/statut",
				HttpMethod.POST, new HttpEntity<>("{\"statut\": \"" + statut + "\"}", entetes),
				String.class);
	}

	/** Rendez-vous commençant dans 30 min : le délai de 2 h de RG-02 est dépassé. */
	private long insererRendezVousBientot(long medecinId, long patientId, String statut,
			String motif) {
		var debut = LocalDateTime.now(FUSEAU_CLINIQUE).plusMinutes(30);
		return insererRendezVous(medecinId, patientId, debut.toLocalDate(),
				debut.toLocalTime().withSecond(0).withNano(0), statut, motif);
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

	private int lignesHistorique(long rdvId) {
		return jdbc.queryForObject(
				"SELECT COUNT(*) FROM historique_statut WHERE rendez_vous_id = ?",
				Integer.class, rdvId);
	}

	@Test
	void unSecretaireMarqueUnPatientArriveAujourdhuiEtLeChangementEstHistorise() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long secretaire = creerSecretaire();
		// Aujourd'hui dans le fuseau de la clinique (RG-07).
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifArrivee"));

		var reponse = marquerArrive(jeton(secretaire), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(reponse.getBody()).contains("\"statut\":\"ARRIVE\"");
		assertThat(statutEnBase(rdv)).isEqualTo("ARRIVE");

		// RG-16 : la dernière ligne est RESERVE → ARRIVE, écrite par le secrétaire.
		var ligne = jdbc.queryForMap("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id DESC LIMIT 1""",
				rdv);
		assertThat(ligne.get("ancien_statut")).isEqualTo("RESERVE");
		assertThat(ligne.get("nouveau_statut")).isEqualTo("ARRIVE");
		assertThat(((Number) ligne.get("auteur_id")).longValue()).isEqualTo(secretaire);
	}

	@Test
	void unRendezVousConfirmeDuJourPasseEgalementAArrive() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"CONFIRME", cleUnique("MarquageMotifConfirme"));

		var reponse = marquerArrive(jeton(creerSecretaire()), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(statutEnBase(rdv)).isEqualTo("ARRIVE");
	}

	@Test
	void unRendezVousDUnAutreJourEstRefuseEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE).plusDays(1),
				"RESERVE", cleUnique("MarquageMotifDemain"));

		var reponse = marquerArrive(jeton(creerSecretaire()), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-07");
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void unRendezVousDejaArriveAutreStatutEstRefuseEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		String jeton = jeton(creerSecretaire());

		for (String statut : List.of("ARRIVE", "TERMINE", "ANNULE", "ABSENT")) {
			long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
					statut, cleUnique("MarquageMotif" + statut));

			var reponse = marquerArrive(jeton, rdv);

			assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(reponse.getBody()).contains("RG-04");
			assertThat(statutEnBase(rdv)).isEqualTo(statut);
			assertThat(lignesHistorique(rdv)).isZero();
		}
	}

	@Test
	void unRendezVousInconnuEstRefuseEn404() {
		String jeton = jeton(creerSecretaire());

		var reponse = marquerArrive(jeton, 999999L);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void unSecretaireMarqueUnPatientAbsentApresLheureDebutEtLeChangementEstHistorise() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long secretaire = creerSecretaire();
		// Aujourd'hui, heure de début déjà dépassée (RG-07).
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				LocalTime.of(0, 0), "RESERVE", cleUnique("MarquageMotifAbsence"));

		var reponse = marquerAbsent(jeton(secretaire), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(reponse.getBody()).contains("\"statut\":\"ABSENT\"");
		assertThat(statutEnBase(rdv)).isEqualTo("ABSENT");

		// RG-16 : la dernière ligne est RESERVE → ABSENT, écrite par le secrétaire.
		var ligne = jdbc.queryForMap("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id DESC LIMIT 1""",
				rdv);
		assertThat(ligne.get("ancien_statut")).isEqualTo("RESERVE");
		assertThat(ligne.get("nouveau_statut")).isEqualTo("ABSENT");
		assertThat(((Number) ligne.get("auteur_id")).longValue()).isEqualTo(secretaire);
	}

	@Test
	void unRendezVousConfirmeDuJourPasseEgalementAAbsent() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		// RG-04 : la confirmation est facultative, les deux états donnent ABSENT.
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				LocalTime.of(0, 0), "CONFIRME", cleUnique("MarquageMotifAbsenceConfirme"));

		var reponse = marquerAbsent(jeton(creerSecretaire()), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(statutEnBase(rdv)).isEqualTo("ABSENT");
	}

	@Test
	void uneAbsenceAvantLheureDebutEstRefuseeEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		// Le dernier instant de la journée : l'heure de début n'est pas atteinte,
		// quelle que soit l'heure d'exécution du test (une heure fixe du type
		// 22:00 le serait déjà 2 h sur 24). Le rendez-vous n'appartient qu'à ce
		// patient et ce médecin : le débordement sur le lendemain ne heurte
		// personne.
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				LocalTime.MAX, "CONFIRME", cleUnique("MarquageMotifAvantHeure"));

		var reponse = marquerAbsent(jeton(creerSecretaire()), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-07");
		assertThat(statutEnBase(rdv)).isEqualTo("CONFIRME");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void uneAbsenceDUnAutreJourEstRefuseeEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE).plusDays(1),
				LocalTime.of(0, 0), "RESERVE", cleUnique("MarquageMotifAbsenceDemain"));

		var reponse = marquerAbsent(jeton(creerSecretaire()), rdv);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-07");
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void uneAbsenceSurUnAutreStatutEstRefuseeEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		String jeton = jeton(creerSecretaire());

		for (String statut : List.of("ARRIVE", "TERMINE", "ANNULE", "ABSENT")) {
			long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
					statut, cleUnique("MarquageMotifStatut" + statut));

			var reponse = marquerAbsent(jeton, rdv);

			assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(reponse.getBody()).contains("RG-04");
			assertThat(statutEnBase(rdv)).isEqualTo(statut);
			assertThat(lignesHistorique(rdv)).isZero();
		}
	}

	@Test
	void lesAutresRolesNePeuventPasMarquerUneAbsence() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				LocalTime.of(0, 0), "RESERVE", cleUnique("MarquageMotifRefusAbsence"));

		assertThat(marquerAbsent(jeton(medecin), rdv).getStatusCode())
				.isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(marquerAbsent(jeton(patient), rdv).getStatusCode())
				.isEqualTo(HttpStatus.FORBIDDEN);

		// Aucun changement : le rendez-vous reste RESERVE sans historique.
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void uneSecretaireConfirmeUnRendezVousReserveEtLeChangementEstHistorise() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long secretaire = creerSecretaire();
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifConfirme"));

		var reponse = changerStatut(jeton(secretaire), rdv, "CONFIRME");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(statutEnBase(rdv)).isEqualTo("CONFIRME");

		// RG-16 : RESERVE → CONFIRME, auteur = le secrétaire.
		var ligne = jdbc.queryForMap("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ? ORDER BY id DESC LIMIT 1""",
				rdv);
		assertThat(ligne.get("ancien_statut")).isEqualTo("RESERVE");
		assertThat(ligne.get("nouveau_statut")).isEqualTo("CONFIRME");
		assertThat(((Number) ligne.get("auteur_id")).longValue()).isEqualTo(secretaire);
	}

	@Test
	void uneSecretaireTermineUnRendezVousArrive() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"ARRIVE", cleUnique("MarquageMotifTermine"));

		var reponse = changerStatut(jeton(creerSecretaire()), rdv, "TERMINE");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(statutEnBase(rdv)).isEqualTo("TERMINE");
	}

	@Test
	void uneAnnulationParLaSecretaireEstAccepteeMemeAMoinsDeDeuxHeures() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		// RG-02 : le délai de 2 h ne vise que le patient — début dans 30 min.
		long rdv = insererRendezVousBientot(medecin, patient, "CONFIRME",
				cleUnique("MarquageMotifAnnulationProche"));

		var reponse = changerStatut(jeton(creerSecretaire()), rdv, "ANNULE");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(statutEnBase(rdv)).isEqualTo("ANNULE");
		assertThat(lignesHistorique(rdv)).isEqualTo(1);
	}

	@Test
	void uneTransitionHorsCycleDeVieEstRefuseeEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifHorsCycle"));

		var reponse = changerStatut(jeton(creerSecretaire()), rdv, "TERMINE");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("RG-04");
		assertThat(reponse.getBody()).contains("les statuts autorisés sont : CONFIRME, ARRIVE, "
				+ "ANNULE, ABSENT");
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void unStatutInconnuEstRefuseEn400() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifStatutInconnu"));

		var reponse = changerStatut(jeton(creerSecretaire()), rdv, "EN_COURS");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(reponse.getBody()).contains("Statut invalide");
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
	}

	@Test
	void lesAutresRolesNePeuventPasChangerUnStatut() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifRefusStatut"));

		assertThat(changerStatut(jeton(medecin), rdv, "ANNULE").getStatusCode())
				.isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(changerStatut(jeton(patient), rdv, "ANNULE").getStatusCode())
				.isEqualTo(HttpStatus.FORBIDDEN);

		var sansJeton = rest.exchange(
				"/api/secretariat/rendez-vous/" + rdv + "/statut", HttpMethod.POST,
				new HttpEntity<>("{\"statut\": \"ANNULE\"}", enteteJson()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}

	@Test
	void deuxMarquagesSimultanesSurLeMemeRendezVousUneSeuleReussit() throws Exception {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		String jeton = jeton(creerSecretaire());
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifSimultane"));

		// Les deux requêtes partent réellement en même temps : le verrou @Version
		// (RG-16) tranche, un seul marquage est écrit.
		int participants = 2;
		var depart = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(participants);
		try {
			List<Callable<ResponseEntity<String>>> taches = new ArrayList<>();
			for (int i = 0; i < participants; i++) {
				taches.add(() -> {
					depart.await(5, TimeUnit.SECONDS);
					return marquerArrive(jeton, rdv);
				});
			}
			var futurs = taches.stream().map(executor::submit).toList();
			depart.countDown();
			List<ResponseEntity<String>> reponses = new ArrayList<>();
			for (var futur : futurs) {
				reponses.add(futur.get(10, TimeUnit.SECONDS));
			}

			long succes = reponses.stream()
					.filter(r -> r.getStatusCode() == HttpStatus.OK).count();
			assertThat(succes).as("un seul marquage doit réussir").isEqualTo(1);
			// L'autre est refusée : RG-04 si elle voit ARRIVE, 409 si elle a
			// perdu le verrou avant de voir le nouveau statut.
			assertThat(reponses).allSatisfy(r -> assertThat(r.getStatusCode())
					.isIn(HttpStatus.OK, HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT));

			// Une seule ligne d'historique RESERVE → ARRIVE.
			assertThat(statutEnBase(rdv)).isEqualTo("ARRIVE");
			assertThat(lignesHistorique(rdv)).isEqualTo(1);
			var ligne = jdbc.queryForMap(
					"SELECT ancien_statut, nouveau_statut FROM historique_statut "
							+ "WHERE rendez_vous_id = ?",
					rdv);
			assertThat(ligne.get("ancien_statut")).isEqualTo("RESERVE");
			assertThat(ligne.get("nouveau_statut")).isEqualTo("ARRIVE");
		} finally {
			executor.shutdownNow();
		}
	}

	@Test
	void lesAutresRolesNePeuventPasMarquerUnPatientArrive() {
		long medecin = creerMedecin();
		long patient = creerPatient("Martin", "Claire");
		long rdv = insererRendezVous(medecin, patient, LocalDate.now(FUSEAU_CLINIQUE),
				"RESERVE", cleUnique("MarquageMotifRefus"));

		for (String jeton : List.of(jeton(medecin), jeton(patient))) {
			var reponse = marquerArrive(jeton, rdv);
			assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		}

		var sansJeton = rest.exchange(
				"/api/secretariat/rendez-vous/" + rdv + "/arrivee", HttpMethod.POST,
				new HttpEntity<>(enteteJson()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		// Aucun changement : le rendez-vous reste RESERVE sans historique.
		assertThat(statutEnBase(rdv)).isEqualTo("RESERVE");
		assertThat(lignesHistorique(rdv)).isZero();
	}
}
