package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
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
import tools.jackson.databind.ObjectMapper;

/**
 * Parcours complet P3 + RG-05/RG-13 sur un vrai PostgreSQL (Testcontainers) :
 * un médecin définit ses disponibilités, le calcul produit des créneaux à
 * venir en heure locale, groupés par jour, et le catalogue n'expose aucune
 * donnée de compte.
 *
 * L'exclusion des créneaux occupés par un rendez-vous actif (RG-05) n'est
 * pas testée ici : la table {@code rendez_vous} arrive en S4 (issue #15) —
 * elle est couverte en unitaire par {@code ProfilMedecinServiceTest} (ADR
 * 0005). Les comptes sont insérés en base directement : le médecin créé par
 * l'API serait verrouillé RG-19 (couvert par {@link CreationMedecinIntegrationTest}).
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CreneauxMedecinIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	/** Jackson 3 (Spring Boot 4) : pour lire les corps JSON de l'API. */
	@Autowired
	private ObjectMapper mapper;

	/** Fuseau de la clinique (configuration par défaut, RG-13). */
	private static final ZoneId FUSEAU = ZoneId.of("Europe/Paris");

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
		String email = cleUnique("cren-admin") + "@example.fr";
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

	/** Spécialité créée par l'API (A3) — nécessaire à la création d'un médecin. */
	private long creerSpecialite(String jeton) {
		var reponse = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(cleUnique("CardiologieCren")),
						enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		try {
			return mapper.readTree(reponse.getBody()).get("id").longValue();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible", e);
		}
	}

	/**
	 * Médecin direct en base (compte non verrouillé, RG-19) : renvoie son
	 * identifiant et son mot de passe de test est toujours
	 * {@code motDePasse12345}.
	 */
	private long creerMedecinDirect(long specialiteId) {
		String email = cleUnique("cren-medecin") + "@example.fr";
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

	private void ajoutePlage(String jeton, int jour, String debut, String fin) {
		var reponse = rest.postForEntity("/api/medecin/disponibilites",
				entete("""
						{"jourSemaine": %d, "heureDebut": "%s", "heureFin": "%s"}"""
						.formatted(jour, debut, fin),
						enteteAutorisee(jeton)),
				String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
	}

	@Test
	void lesCreneauxLibresSontCalculesEnHeureLocale() {
		long specialiteId = creerSpecialite(jetonAdmin());
		long medecinId = creerMedecinDirect(specialiteId);
		String jeton = jetonMedecin(medecinId);
		// Lundi, 09:00-10:00, 30 min de consultation : 09:00 et 09:30.
		ajoutePlage(jeton, 1, "09:00", "10:00");

		Instant avant = Instant.now();
		var reponse = rest.exchange("/api/medecins/" + medecinId + "/creneaux", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		try {
			var corps = mapper.readTree(reponse.getBody());
			assertThat(corps.get("medecinId").longValue()).isEqualTo(medecinId);
			assertThat(corps.get("nom").asString()).isEqualTo("Docteur");
			assertThat(corps.get("specialite").asString()).startsWith("Cardiologie");
			assertThat(corps.get("dureeConsultationMinutes").intValue()).isEqualTo(30);
			// RG-13 : le fuseau accompagne les instants UTC, l'affichage s'en sert.
			assertThat(corps.get("fuseau").asString()).isEqualTo("Europe/Paris");

			var jours = corps.get("jours");
			assertThat(jours.isArray()).isTrue();
			assertThat(jours.size()).isGreaterThan(0);
			for (var jour : jours) {
				// Les créneaux d'une plage hebdomadaire tombent tous le même
				// jour local (ici : lundi).
				assertThat(LocalDate.parse(jour.get("date").asString()).getDayOfWeek())
						.isEqualTo(DayOfWeek.MONDAY);
				for (var creneau : jour.get("creneaux")) {
					Instant debut = Instant.parse(creneau.get("debut").asString());
					Instant fin = Instant.parse(creneau.get("fin").asString());
					// RG-05 : à venir, dans l'horizon de 8 semaines, et de la
					// durée exacte d'une consultation.
					assertThat(debut).isAfter(avant);
					assertThat(debut).isBefore(avant.plus(56, ChronoUnit.DAYS).plusSeconds(60));
					assertThat(ChronoUnit.MINUTES.between(debut, fin)).isEqualTo(30);
					// RG-13 : aligné sur 09:00 ou 09:30 en heure de Paris.
					int minuteJour = LocalTime.ofInstant(debut, FUSEAU).toSecondOfDay() / 60;
					assertThat(minuteJour).isIn(9 * 60, 9 * 60 + 30);
				}
			}
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + reponse.getBody(), e);
		}
	}

	@Test
	void unMedecinSansDisponibiliteNaAucunCreneau() {
		long specialiteId = creerSpecialite(jetonAdmin());
		long medecinId = creerMedecinDirect(specialiteId);
		String jeton = jetonMedecin(medecinId);

		var reponse = rest.exchange("/api/medecins/" + medecinId + "/creneaux", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jeton)), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		// Liste vide : le client affiche « aucun créneau disponible » (P3).
		assertThat(reponse.getBody()).contains("\"jours\":[]");
	}

	@Test
	void leCatalogueNeExposeAucuneDonneeDeCompte() {
		String jetonAdmin = jetonAdmin();
		long specialiteId = creerSpecialite(jetonAdmin);
		long medecinId = creerMedecinDirect(specialiteId);
		String email = jdbc.queryForObject("SELECT email FROM utilisateur WHERE id = ?",
				String.class, medecinId);

		var reponse = rest.exchange("/api/medecins", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonAdmin)), String.class);

		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		// Le médecin apparaît, avec sa spécialité…
		assertThat(reponse.getBody()).contains("\"nom\":\"Docteur\"")
				.contains("Cardiologie");
		// … mais jamais son email (RG-12) : ni ici ni dans son profil.
		assertThat(reponse.getBody()).doesNotContain(email);

		var profil = rest.exchange("/api/medecins/" + medecinId + "/creneaux", HttpMethod.GET,
				new HttpEntity<String>(enteteAutorisee(jetonAdmin)), String.class);
		assertThat(profil.getBody()).doesNotContain(email);
	}

	@Test
	void consulterSansJetonRenvoie401() {
		var sansJeton = rest.exchange("/api/medecins", HttpMethod.GET,
				new HttpEntity<String>(new HttpHeaders()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

		var profil = rest.exchange("/api/medecins/1/creneaux", HttpMethod.GET,
				new HttpEntity<String>(new HttpHeaders()), String.class);
		assertThat(profil.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}
}
