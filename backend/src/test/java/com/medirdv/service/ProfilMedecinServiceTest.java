package com.medirdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CreneauResponse;
import com.medirdv.dto.JourCreneauxResponse;
import com.medirdv.dto.MedecinResumeResponse;
import com.medirdv.entity.Disponibilite;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Specialite;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.DisponibiliteRepository;
import com.medirdv.repository.MedecinRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Calcul des créneaux libres (P3) : RG-05 (découpage des disponibilités,
 * créneaux passés et hors horizon retirés, rendez-vous actif retiré), RG-13
 * (heures locales du fuseau de la clinique, converties en UTC, heure d'été
 * comprise) et l'affichage « aucun créneau » du médecin sans disponibilité.
 *
 * L'heure est figée par {@code Clock.fixed} : aucun test n'attend le temps
 * réel. Les lundis utilisés sont le 4 janvier 2027 (hiver, UTC+1) et le
 * 5 juillet 2027 (été, UTC+2).
 */
@ExtendWith(MockitoExtension.class)
class ProfilMedecinServiceTest {

	/** Lundi 4 janvier 2027, 08:00 en Europe/Paris (07:00Z, hiver). */
	private static final Clock HIVER = Clock.fixed(Instant.parse("2027-01-04T07:00:00Z"),
			ZoneId.of("Europe/Paris"));

	@Mock
	private MedecinRepository medecins;

	@Mock
	private DisponibiliteRepository disponibilites;

	@Mock
	private RendezVousActifs rendezVousActifs;

	private ProfilMedecinService service;

	@BeforeEach
	void initialiser() {
		// Horizon de 8 semaines, décision de l'ADR 0005.
		service = new ProfilMedecinService(medecins, disponibilites, rendezVousActifs,
				new CliniqueProperties("Europe/Paris"), new ReservationProperties(56, 2), HIVER);
	}

	private static Medecin medecin(long id, int dureeConsultation) {
		return medecin(id, "Benali", "Karim", "Cardiologie", dureeConsultation, true);
	}

	private static Medecin medecin(long id, String nom, String prenom, String specialite,
			int dureeConsultation, boolean actif) {
		var compte = new Utilisateur("medecin" + id + "@example.fr", "$2a$hash", nom, prenom,
				RoleUtilisateur.MEDECIN, actif, false);
		var medecin = new Medecin(compte, new Specialite(specialite), dureeConsultation);
		ReflectionTestUtils.setField(medecin, "id", id);
		return medecin;
	}

	private static Disponibilite dispo(Medecin proprietaire, int jour, String debut, String fin) {
		return new Disponibilite(proprietaire, jour, LocalTime.parse(debut), LocalTime.parse(fin));
	}

	/** Débuts (ISO-8601 UTC) des créneaux d'un jour de la réponse. */
	private static List<String> debuts(JourCreneauxResponse jour) {
		return jour.creneaux().stream().map(CreneauResponse::debut).toList();
	}

	@Test
	void decoupeLesPlagesEnCreneauxEnHeureLocale() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:30")));

		var reponse = service.creneaux(1L);

		// RG-05 : 09:00, 09:30, 10:00 (10:30 déborderait de la plage) — et la
		// plage se rejoue chaque lundi dans l'horizon de 8 semaines.
		assertThat(reponse.jours()).hasSize(8);
		var premier = reponse.jours().getFirst();
		assertThat(premier.date()).isEqualTo("2027-01-04");
		// RG-13 : 09:00 en Europe/Paris = 08:00Z en hiver (UTC+1).
		assertThat(debuts(premier)).containsExactly("2027-01-04T08:00:00Z",
				"2027-01-04T08:30:00Z", "2027-01-04T09:00:00Z");
		assertThat(premier.creneaux().getFirst().fin()).isEqualTo("2027-01-04T08:30:00Z");

		// Les jours sont locaux et tous de même semaine (ici : lundis).
		assertThat(reponse.jours()).allSatisfy(jour -> assertThat(
				LocalDate.parse(jour.date()).getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY));

		assertThat(reponse.medecinId()).isEqualTo(1L);
		assertThat(reponse.nom()).isEqualTo("Benali");
		assertThat(reponse.prenom()).isEqualTo("Karim");
		assertThat(reponse.specialite()).isEqualTo("Cardiologie");
		assertThat(reponse.dureeConsultationMinutes()).isEqualTo(30);
		assertThat(reponse.fuseau()).isEqualTo("Europe/Paris");
	}

	@Test
	void retireLesCreneauxDontLeDebutEstPasse() {
		// Lundi 09:15 en Europe/Paris : le créneau de 09:00 est dépassé.
		var aNeufEtQuinze = Clock.fixed(Instant.parse("2027-01-04T08:15:00Z"),
				ZoneId.of("Europe/Paris"));
		service = new ProfilMedecinService(medecins, disponibilites, rendezVousActifs,
				new CliniqueProperties("Europe/Paris"), new ReservationProperties(56, 2),
				aNeufEtQuinze);
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:30")));

		var reponse = service.creneaux(1L);

		assertThat(debuts(reponse.jours().getFirst()))
				.containsExactly("2027-01-04T08:30:00Z", "2027-01-04T09:00:00Z");
		// Les créneaux des lundis suivants sont toujours là, complets.
		assertThat(debuts(reponse.jours().get(1))).hasSize(3);
	}

	@Test
	void borneLesCreneauxALHorizonDeReservation() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:30")));

		var reponse = service.creneaux(1L);

		// Horizon de 8 semaines : le lundi 1er mars 2027 (09:00 locales =
		// 08:00Z) dépasse la limite du 1er mars à 07:00Z — non proposé.
		Instant limite = Instant.parse("2027-01-04T07:00:00Z").plus(56, ChronoUnit.DAYS);
		assertThat(reponse.jours().getLast().date()).isEqualTo("2027-02-22");
		assertThat(reponse.jours()).allSatisfy(jour -> jour.creneaux().forEach(creneau -> assertThat(
				Instant.parse(creneau.debut())).isBefore(limite)));
	}

	@Test
	void retireLesCreneauxOccupesParUnRendezVousActif() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:30")));
		// RG-05 : un rendez-vous occupe 09:00-09:30 locales (08:00Z-08:30Z).
		given(rendezVousActifs.parMedecin(eq(1L), any(Instant.class), any(Instant.class)))
				.willReturn(List.of(new Periode(Instant.parse("2027-01-04T08:00:00Z"),
						Instant.parse("2027-01-04T08:30:00Z"))));

		var reponse = service.creneaux(1L);

		// Seul le créneau de 09:00 disparaît ; celui de 09:30 ne fait que se
		// toucher avec la fin du rendez-vous, ce n'est pas un chevauchement.
		assertThat(debuts(reponse.jours().getFirst())).containsExactly("2027-01-04T08:30:00Z",
				"2027-01-04T09:00:00Z");
		// La fenêtre interrogée couvre bien les créneaux générés.
		verify(rendezVousActifs).parMedecin(eq(1L), any(Instant.class), any(Instant.class));
	}

	@Test
	void unRendezVousAnnuleNeBloquePlusLeCreneau() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:30")));
		// Le port ne renvoie que les rendez-vous actifs : l'annulation l'a
		// retiré, le créneau réapparaît (critère d'acceptation de P3).
		given(rendezVousActifs.parMedecin(anyLong(), any(Instant.class), any(Instant.class)))
				.willReturn(List.of());

		var reponse = service.creneaux(1L);

		assertThat(debuts(reponse.jours().getFirst())).containsExactly("2027-01-04T08:00:00Z",
				"2027-01-04T08:30:00Z", "2027-01-04T09:00:00Z");
	}

	@Test
	void unMedecinSansDisponibiliteNaAucunCreneau() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of());

		var reponse = service.creneaux(1L);

		// Liste vide : c'est le client qui affiche « aucun créneau » (P3).
		assertThat(reponse.jours()).isEmpty();
	}

	@Test
	void unMedecinInconnuEstIntrouvable() {
		given(medecins.findById(999L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> service.creneaux(999L)).isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Médecin introuvable");
	}

	@Test
	void unePlageDeFinDeSoireeNeBouclePas() {
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		// 23:00-23:59 : un seul créneau de 30 min tient (23:00-23:30). Le
		// suivant déborderait de la plage et de minuit — sans la comparaison
		// en secondes de la journée, LocalTime.reviendrait à 00:00 et la
		// boucle tournerait indéfiniment.
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "23:00", "23:59")));

		var reponse = service.creneaux(1L);

		// 23:00-23:59 : un seul créneau de 30 minutes tient (23:00-23:30).
		// Le suivant (23:30-00:00) déborderait de la plage ET de minuit :
		// sans la comparaison en secondes de la journée, LocalTime.reviendrait
		// à 00:00 et la boucle tournerait indéfiniment.
		assertThat(debuts(reponse.jours().getFirst())).containsExactly("2027-01-04T22:00:00Z");
	}

	@Test
	void convertitLesHeuresEnEteCommeEnHiver() {
		// Lundi 5 juillet 2027, 07:00 en Europe/Paris (été, UTC+2).
		var enEte = Clock.fixed(Instant.parse("2027-07-05T05:00:00Z"), ZoneId.of("Europe/Paris"));
		service = new ProfilMedecinService(medecins, disponibilites, rendezVousActifs,
				new CliniqueProperties("Europe/Paris"), new ReservationProperties(56, 2), enEte);
		given(medecins.findById(1L)).willReturn(Optional.of(medecin(1L, 30)));
		given(disponibilites.findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(1L))
				.willReturn(List.of(dispo(medecin(1L, 30), 1, "09:00", "10:00")));

		var reponse = service.creneaux(1L);

		// RG-13 : « lundi 9h » reste un lundi 9h : 09:00 CEST = 07:00Z.
		assertThat(debuts(reponse.jours().getFirst()))
				.containsExactly("2027-07-05T07:00:00Z", "2027-07-05T07:30:00Z");
	}

	@Test
	void listeLesMedecinsPourOuvrirUnProfil() {
		given(medecins.listerActifsAvecCompte()).willReturn(List.of(medecin(10L, 30)));

		var liste = service.listerMedecins(null, null);

		// La fiche courte ne contient ni email ni mot de passe : ni l'un ni
		// l'autre n'existe d'ailleurs dans le DTO (RG-12).
		assertThat(liste).containsExactly(new MedecinResumeResponse(10L, "Benali", "Karim",
				"Cardiologie"));
	}

	@Test
	void rechercheParSpecialiteSansCasse() {
		var cardiologue = medecin(10L, 30);
		var pediatricien = medecin(11L, "Lefèvre", "Élodie", "Pédiatrie", 30, true);
		given(medecins.listerActifsAvecCompte()).willReturn(List.of(cardiologue, pediatricien));

		var liste = service.listerMedecins("PEDIATRIE", null);

		assertThat(liste).containsExactly(new MedecinResumeResponse(11L, "Lefèvre", "Élodie",
				"Pédiatrie"));
	}

	@Test
	void rechercheParNomSansCasseNiAccents() {
		var cardiologue = medecin(10L, 30);
		var pediatricien = medecin(11L, "Lefèvre", "Élodie", "Pédiatrie", 30, true);
		given(medecins.listerActifsAvecCompte()).willReturn(List.of(cardiologue, pediatricien));

		// P2 : « lefevre » retrouve « Lefèvre », et une partie du prénom suffit.
		assertThat(service.listerMedecins(null, "lefevre"))
				.extracting(MedecinResumeResponse::id).containsExactly(11L);
		assertThat(service.listerMedecins(null, "elodie"))
				.extracting(MedecinResumeResponse::id).containsExactly(11L);
		// Les deux filtres se cumulent.
		assertThat(service.listerMedecins("Pediatrie", "LEFEVRE"))
				.extracting(MedecinResumeResponse::id).containsExactly(11L);
	}

	@Test
	void unMedecinDesactiveNapparaitPasDansLaRecherche() {
		var actif = medecin(10L, 30);
		var desactive = medecin(11L, "Lefèvre", "Élodie", "Pédiatrie", 30, false);
		given(medecins.listerActifsAvecCompte()).willReturn(List.of(actif, desactive));

		assertThat(service.listerMedecins(null, null))
				.extracting(MedecinResumeResponse::id).containsExactly(10L);
		// Même en cherchant son nom (RG-17).
		assertThat(service.listerMedecins(null, "lefevre")).isEmpty();
	}

	@Test
	void rechercheSansCorrespondanceRenvoieUneListeVide() {
		given(medecins.listerActifsAvecCompte()).willReturn(List.of(medecin(10L, 30)));

		assertThat(service.listerMedecins("Cardiologie", "inconnu")).isEmpty();
	}

	@Test
	void unMedecinDesactiveNapasDeCreneauxConsultables() {
		given(medecins.findById(11L)).willReturn(Optional.of(
				medecin(11L, "Lefèvre", "Élodie", "Pédiatrie", 30, false)));

		// RG-17 : le profil d'un médecin désactivé est introuvable comme un
		// identifiant inexistant.
		assertThatThrownBy(() -> service.creneaux(11L))
				.isInstanceOf(RessourceIntrouvable.class)
				.hasMessageContaining("Médecin introuvable");
	}
}
