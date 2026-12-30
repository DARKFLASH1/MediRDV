package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Réservation d'un créneau (P4, sprint S4) sur un vrai PostgreSQL
 * (Testcontainers) : création au statut RESERVE et historisation (RG-16),
 * retrait du créneau des disponibilités (RG-05 via le port réel), refus des
 * chevauchements médecin (RG-01) et patient (RG-03), validation du motif
 * (RG-14), contrôle du créneau (RG-15) et concurrence réelle sur le même
 * créneau (contrainte d'exclusion, ADR 0001).
 *
 * La base est partagée entre les tests : chaque compte, spécialité et créneau
 * utilise un identifiant unique, et les dates sont prises une semaine plus
 * tard (toujours dans l'horizon de 56 jours et dans le futur).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReservationIntegrationTest {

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

	private long creerPatient() {
		long id = insererCompte("rdv-patient", "PATIENT");
		jdbc.update("INSERT INTO patient (utilisateur_id, telephone) VALUES (?, '0600000000')",
				id);
		return id;
	}

	private long creerSpecialite() {
		String nom = cleUnique("Specialite");
		jdbc.update("INSERT INTO specialite (nom) VALUES (?)", nom);
		return jdbc.queryForObject("SELECT id FROM specialite WHERE nom = ?", Long.class, nom);
	}

	/** Crée un médecin actif, sa spécialité et une disponibilité 09:00-10:00. */
	private MedecinTest creerMedecinAvecPlage(LocalDate date, LocalTime debut, LocalTime fin) {
		long id = insererCompte("rdv-medecin", "MEDECIN");
		long specialiteId = creerSpecialite();
		jdbc.update("""
				INSERT INTO medecin (utilisateur_id, specialite_id, duree_consultation_minutes)
				VALUES (?, ?, 30)""", id, specialiteId);
		jdbc.update("""
				INSERT INTO disponibilite (medecin_id, jour_semaine, heure_debut, heure_fin)
				VALUES (?, ?, ?, ?)""", id, date.getDayOfWeek().getValue(), debut, fin);
		return new MedecinTest(id, jetonDuCompte(id));
	}

	private record MedecinTest(long id, String jeton) {
	}

	/** Instant UTC d'un créneau local dans le fuseau de la clinique. */
	private static String instantUtc(LocalDate date, LocalTime heure) {
		return ZonedDateTime.of(date, heure, FUSEAU_CLINIQUE).toInstant().toString();
	}

	private static LocalDate prochainJourOuvre() {
		// Une semaine plus tard, à la même heure locale : toujours futur et
		// bien dans l'horizon de 56 jours.
		return LocalDate.now(FUSEAU_CLINIQUE).plusWeeks(1);
	}

	private ResponseEntity<String> reserver(String jeton, long medecinId, String debut,
			String motif) {
		String corps = """
				{"medecinId": %d, "debut": "%s", "motif": %s}""".formatted(medecinId, debut,
				motif == null ? "null" : "\"" + motif + "\"");
		return rest.exchange("/api/rendez-vous", HttpMethod.POST,
				new HttpEntity<>(corps, enteteAutorisee(jeton)), String.class);
	}

	@Test
	void unPatientReserveUnCreneauEtLaCreationEstHistoricisee() {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var reponse = reserver(jetonPatient, medecin.id(), debut, "Consultation de contrôle");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		var corps = json(reponse.getBody());
		assertThat(corps.get("statut").asString()).isEqualTo("RESERVE");
		assertThat(corps.get("debut").asString()).isEqualTo(debut);
		assertThat(corps.get("fin").asString()).isEqualTo(instantUtc(date, LocalTime.of(9, 30)));
		assertThat(corps.get("motif").asString()).isEqualTo("Consultation de contrôle");
		assertThat(corps.get("patientId").longValue()).isEqualTo(patientId);
		assertThat(corps.get("medecinId").longValue()).isEqualTo(medecin.id());
		long rendezVousId = corps.get("id").longValue();

		// RG-16 : une ligne d'historique, ancien statut vide → RESERVE, auteur patient.
		var historique = jdbc.queryForList("""
				SELECT ancien_statut, nouveau_statut, auteur_id
				FROM historique_statut WHERE rendez_vous_id = ?""", rendezVousId);
		assertThat(historique).hasSize(1);
		assertThat(historique.get(0)).containsEntry("ancien_statut", null)
				.containsEntry("nouveau_statut", "RESERVE")
				.containsEntry("auteur_id", patientId);

		// RG-05 : le créneau réservé disparaît des créneaux libres (port réel).
		var creneaux = rest.exchange("/api/medecins/" + medecin.id() + "/creneaux",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jetonPatient)), String.class);
		assertThat(creneaux.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(creneaux.getBody()).doesNotContain(debut);
	}

	@Test
	void unCreneauAnnuleRedevientLibre() {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var reponse = reserver(jetonPatient, medecin.id(), debut, "Contrôle");
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		long rendezVousId = json(reponse.getBody()).get("id").longValue();

		// Un rendez-vous inactif (ANNULE) ne doit plus occuper le créneau.
		jdbc.update("UPDATE rendez_vous SET statut = 'ANNULE' WHERE id = ?", rendezVousId);

		var creneaux = rest.exchange("/api/medecins/" + medecin.id() + "/creneaux",
				HttpMethod.GET, new HttpEntity<>(enteteAutorisee(jetonPatient)), String.class);
		assertThat(creneaux.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(creneaux.getBody()).contains(debut);
	}

	@Test
	void unCreneauDejaReserveParUnAutrePatientEstRefuseEn409() {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		String jetonPatient1 = jetonDuCompte(creerPatient());
		String jetonPatient2 = jetonDuCompte(creerPatient());
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var premiere = reserver(jetonPatient1, medecin.id(), debut, "Première demande");
		assertThat(premiere.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		var seconde = reserver(jetonPatient2, medecin.id(), debut, "Seconde demande");

		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		var erreur = json(seconde.getBody());
		assertThat(erreur.get("code").asString()).isEqualTo("RG-01");
		assertThat(erreur.get("message").asString()).contains("plus disponible");
	}

	@Test
	void unPatientDejaOccupeChezUnAutreMedecinEstRefuseEn409() {
		LocalDate date = prochainJourOuvre();
		String debut = instantUtc(date, LocalTime.of(9, 0));
		var medecin1 = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		var medecin2 = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		long patientId = creerPatient();
		String jetonPatient = jetonDuCompte(patientId);

		var premiere = reserver(jetonPatient, medecin1.id(), debut, "Contrôle");
		assertThat(premiere.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		// RG-03 : même patient, autre médecin, même créneau.
		var seconde = reserver(jetonPatient, medecin2.id(), debut, "Autre médecin");

		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		var erreur = json(seconde.getBody());
		assertThat(erreur.get("code").asString()).isEqualTo("RG-03");
		assertThat(erreur.get("message").asString()).contains("déjà un rendez-vous");
	}

	@Test
	void unMotifVideEstRefuseEn400AvecLaRegleRG14() {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		String jetonPatient = jetonDuCompte(creerPatient());
		String debut = instantUtc(date, LocalTime.of(9, 0));

		var reponse = reserver(jetonPatient, medecin.id(), debut, "   ");

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(reponse.getBody()).get("champs").get(0).get("champ").asString())
				.isEqualTo("motif");
	}

	@Test
	void unCreneauHorsDisponibiliteNonAligneOuPasseEstRefuseEn400AvecRG15() {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		String jetonPatient = jetonDuCompte(creerPatient());

		// Hors disponibilité : 11:00 locale alors que la plage est 09:00-10:00.
		var horsPlage = reserver(jetonPatient, medecin.id(),
				instantUtc(date, LocalTime.of(11, 0)), "Contrôle");
		assertThat(horsPlage.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(horsPlage.getBody()).get("code").asString()).isEqualTo("RG-15");

		// Non aligné : 09:15 n'est pas un début de consultation de 30 min.
		var nonAligne = reserver(jetonPatient, medecin.id(),
				instantUtc(date, LocalTime.of(9, 15)), "Contrôle");
		assertThat(nonAligne.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(nonAligne.getBody()).get("code").asString()).isEqualTo("RG-15");

		// Passé : un instant il y a une heure.
		var passe = reserver(jetonPatient, medecin.id(),
				java.time.Instant.now().minus(1, ChronoUnit.HOURS).toString(), "Contrôle");
		assertThat(passe.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(json(passe.getBody()).get("code").asString()).isEqualTo("RG-15");
	}

	@Test
	void deuxReservationsSimultaneesSurLeMemeCreneauUneSeuleReussit() throws Exception {
		LocalDate date = prochainJourOuvre();
		var medecin = creerMedecinAvecPlage(date, LocalTime.of(9, 0), LocalTime.of(10, 0));
		String jeton1 = jetonDuCompte(creerPatient());
		String jeton2 = jetonDuCompte(creerPatient());
		String debut = instantUtc(date, LocalTime.of(9, 0));

		// Les deux requêtes partent réellement en même temps : la contrainte
		// d'exclusion PostgreSQL (ADR 0001) garantit qu'une seule réussit.
		int participants = 2;
		var depart = new CountDownLatch(1);
		var executor = Executors.newFixedThreadPool(participants);
		try {
			List<Callable<ResponseEntity<String>>> taches = new ArrayList<>();
			for (String jeton : List.of(jeton1, jeton2)) {
				taches.add(() -> {
					depart.await(5, TimeUnit.SECONDS);
					return reserver(jeton, medecin.id(), debut, "Demande simultanée");
				});
			}
			var futurs = taches.stream().map(executor::submit).toList();
			depart.countDown();
			List<ResponseEntity<String>> reponses = new ArrayList<>();
			for (var futur : futurs) {
				reponses.add(futur.get(10, TimeUnit.SECONDS));
			}

			long succes = reponses.stream()
					.filter(r -> r.getStatusCode() == HttpStatus.CREATED).count();
			long conflits = reponses.stream()
					.filter(r -> r.getStatusCode() == HttpStatus.CONFLICT).count();
			assertThat(succes).as("une seule réservation doit réussir").isEqualTo(1);
			assertThat(conflits).as("l'autre doit être refusée en 409").isEqualTo(1);
			var conflit = reponses.stream()
					.filter(r -> r.getStatusCode() == HttpStatus.CONFLICT).findFirst()
					.orElseThrow();
			assertThat(json(conflit.getBody()).get("code").asString()).isEqualTo("RG-01");
		} finally {
			executor.shutdownNow();
		}

		// Un seul rendez-vous actif existe pour ce médecin sur ce créneau.
		Integer actifs = jdbc.queryForObject("""
				SELECT COUNT(*) FROM rendez_vous
				WHERE medecin_id = ? AND statut IN ('RESERVE', 'CONFIRME', 'ARRIVE')""",
				Integer.class, medecin.id());
		assertThat(actifs).isEqualTo(1);
	}
}
