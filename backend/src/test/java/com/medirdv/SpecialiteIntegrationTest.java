package com.medirdv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medirdv.dto.TokenResponse;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Parcours complet A3 sur un vrai PostgreSQL (Testcontainers) : l'admin crée,
 * renomme et supprime des spécialités, RG-11 est vérifié de bout en bout —
 * refus applicatif des doublons et des suppressions rattachées, puis la clé
 * étrangère {@code ON DELETE RESTRICT} comme filet de sécurité.
 *
 * Le compte admin est inséré directement en base (l'initialiseur de profil dev
 * ne tourne pas ici) et un médecin rattaché est inséré en SQL pour tester le
 * refus de suppression.
 */
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SpecialiteIntegrationTest {

	@Autowired
	private TestRestTemplate rest;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encodeurMotsDePasse;

	/** Jackson 3 (Spring Boot 4) : pour lire les corps JSON de l'API. */
	@Autowired
	private tools.jackson.databind.ObjectMapper mapper;

	private static final AtomicInteger COMPTEUR = new AtomicInteger();

	/** Identifiant unique à chaque appel : la base est partagée entre les tests. */
	private static String cleUnique(String prefixe) {
		return prefixe + COMPTEUR.incrementAndGet();
	}

	private HttpEntity<String> entete(String corps) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		return new HttpEntity<>(corps, entetes);
	}

	private HttpHeaders enteteAdmin(String jeton) {
		var entetes = new HttpHeaders();
		entetes.setContentType(MediaType.APPLICATION_JSON);
		entetes.set(HttpHeaders.AUTHORIZATION, "Bearer " + jeton);
		return entetes;
	}

	/** Insère un compte ADMIN actif et renvoie son jeton de connexion. */
	private String jetonAdmin() {
		// Préfixe propre à cette classe : toutes les classes d'intégration
		// partagent la même base Testcontainers.
		String email = cleUnique("spec-admin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Admin', 'Test', 'ADMIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasseAdmin123"));
		var reponse = rest.postForEntity("/api/auth/connexion",
				entete("{\"email\": \"%s\", \"motDePasse\": \"motDePasseAdmin123\"}".formatted(email)),
				TokenResponse.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
		return reponse.getBody().token();
	}

	/** Insère directement un médecin rattaché à la spécialité donnée. */
	private void rattacherUnMedecin(long specialiteId) {
		String email = cleUnique("spec-medecin") + "@example.fr";
		jdbc.update("""
				INSERT INTO utilisateur (email, mot_de_passe_hash, nom, prenom, role, actif)
				VALUES (?, ?, 'Docteur', 'Test', 'MEDECIN', TRUE)""",
				email, encodeurMotsDePasse.encode("motDePasse12345"));
		Long utilisateurId = jdbc.queryForObject(
				"SELECT id FROM utilisateur WHERE lower(email) = ?", Long.class, email);
		jdbc.update("INSERT INTO medecin (utilisateur_id, specialite_id) VALUES (?, ?)",
				utilisateurId, specialiteId);
	}

	private long creerSpecialite(String jeton, String nom) {
		var reponse = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(nom), enteteAdmin(jeton)), String.class);
		assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		return extraitId(reponse.getBody());
	}

	/** Lit l'identifiant de la réponse de création {@code {"id":…,"nom":…}}. */
	private long extraitId(String corpsJson) {
		try {
			return mapper.readTree(corpsJson).get("id").longValue();
		} catch (Exception e) {
			throw new IllegalStateException("Corps illisible : " + corpsJson, e);
		}
	}

	@Test
	void unAdminCreeRenommeEtSupprimeUneSpecialite() {
		String jeton = jetonAdmin();
		String nom = cleUnique("CardiologieSpec");

		long id = creerSpecialite(jeton, nom);

		// La spécialité apparaît dans la liste (utilisée par A1 ensuite).
		var liste = rest.exchange("/api/admin/specialites", HttpMethod.GET,
				new HttpEntity<String>(enteteAdmin(jeton)), String.class);
		assertThat(liste.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(liste.getBody()).contains(nom);

		// Renommage.
		var renomme = rest.exchange("/api/admin/specialites/" + id, HttpMethod.PUT,
				entete("{\"nom\": \"%s modifié\"}".formatted(nom), enteteAdmin(jeton)),
				String.class);
		assertThat(renomme.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(renomme.getBody()).contains("modifié");

		// Suppression d'une spécialité libre : 204.
		var supprime = rest.exchange("/api/admin/specialites/" + id, HttpMethod.DELETE,
				new HttpEntity<String>(enteteAdmin(jeton)), String.class);
		assertThat(supprime.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
	}

	@Test
	void nomDejaUtiliseQuelleQueSoitLaCasseEstRefuse() {
		String jeton = jetonAdmin();
		String nom = cleUnique("Dermatologie");
		creerSpecialite(jeton, nom);

		// Même nom en majuscules : RG-11 refuse.
		var seconde = rest.postForEntity("/api/admin/specialites",
				entete("{\"nom\": \"%s\"}".formatted(nom.toUpperCase()), enteteAdmin(jeton)),
				String.class);

		assertThat(seconde.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(seconde.getBody()).contains("RG-11");
	}

	@Test
	void suppressionRefuseeTantQuUnMedecinEstRattache() {
		String jeton = jetonAdmin();
		long id = creerSpecialite(jeton, cleUnique("Ophtalmologie"));
		rattacherUnMedecin(id);

		// Refus applicatif : le message compte les médecins concernés (RG-11).
		var refuse = rest.exchange("/api/admin/specialites/" + id, HttpMethod.DELETE,
				new HttpEntity<String>(enteteAdmin(jeton)), String.class);
		assertThat(refuse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(refuse.getBody()).contains("RG-11").contains("1 médecin");

		// Filet de sécurité : même en SQL direct, la base refuse (RESTRICT).
		assertThatThrownBy(() -> jdbc.update("DELETE FROM specialite WHERE id = ?", id))
				.isInstanceOf(DataIntegrityViolationException.class);

		// La spécialité est toujours là.
		Integer existe = jdbc.queryForObject(
				"SELECT COUNT(*) FROM specialite WHERE id = ?", Integer.class, id);
		assertThat(existe).isEqualTo(1);
	}

	@Test
	void identifiantInconnuRenvoie404EtLeRoleEstControle() {
		String jeton = jetonAdmin();

		// 404 : la route existe mais l'identifiant non.
		var introuvable = rest.exchange("/api/admin/specialites/999999", HttpMethod.DELETE,
				new HttpEntity<String>(enteteAdmin(jeton)), String.class);
		assertThat(introuvable.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

		// 401 sans jeton : la route est protégée avant le contrôleur (RG-12).
		var sansJeton = rest.exchange("/api/admin/specialites", HttpMethod.GET,
				new HttpEntity<String>(new HttpHeaders()), String.class);
		assertThat(sansJeton.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	private static HttpEntity<String> entete(String corps, HttpHeaders entetes) {
		return new HttpEntity<>(corps, entetes);
	}
}
