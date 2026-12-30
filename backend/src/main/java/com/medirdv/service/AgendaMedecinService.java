package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.dto.AgendaMedecinResponse;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.RendezVousRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agenda du médecin connecté (M2, sprint S5).
 *
 * Règles couvertes :
 * - RG-12 : l'identifiant du médecin vient toujours du jeton, jamais de la
 *   requête ; les rendez-vous d'un autre médecin ne sont jamais renvoyés ;
 * - RG-13 : la date demandée est une date locale du fuseau de la clinique ;
 *   la fenêtre jour/semaine est convertie en instants UTC pour la requête ;
 * - M2 : seuls les rendez-vous actifs (RESERVE, CONFIRME, ARRIVE) occupent la
 *   grille — un rendez-vous annulé n'y figure pas.
 */
@Service
public class AgendaMedecinService {

	private final RendezVousRepository rendezVous;
	private final MedecinRepository medecins;
	private final ZoneId fuseauClinique;
	private final Clock horloge;

	public AgendaMedecinService(RendezVousRepository rendezVous, MedecinRepository medecins,
			CliniqueProperties clinique, Clock horloge) {
		this.rendezVous = rendezVous;
		this.medecins = medecins;
		this.fuseauClinique = clinique.zone();
		this.horloge = horloge;
	}

	/**
	 * Agenda d'un jour ou d'une semaine du médecin connecté.
	 *
	 * @param medecinId Identifiant du médecin connecté (issu du jeton).
	 * @param date      Date locale {@code AAAA-MM-JJ}, ou {@code null} =
	 *                  aujourd'hui dans le fuseau de la clinique.
	 * @param vue       {@code JOUR} ou {@code SEMAINE} (défaut SEMAINE).
	 */
	@Transactional(readOnly = true)
	public AgendaMedecinResponse agenda(Long medecinId, String date, String vue) {
		if (!medecins.existsById(medecinId)) {
			throw new RessourceIntrouvable("Médecin introuvable");
		}
		LocalDate jour = lireDate(date);
		String vueNormalisee = lireVue(vue);

		LocalDate debutJour;
		LocalDate finJourIncluse;
		LocalDate finExclusive;
		if ("JOUR".equals(vueNormalisee)) {
			debutJour = jour;
			finJourIncluse = jour;
			finExclusive = jour.plusDays(1);
		} else {
			debutJour = jour.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
			finJourIncluse = debutJour.plusDays(6);
			finExclusive = debutJour.plusDays(7);
		}

		Instant debut = debutJour.atStartOfDay(fuseauClinique).toInstant();
		Instant fin = finExclusive.atStartOfDay(fuseauClinique).toInstant();
		List<RendezVousResponse> liste = rendezVous
				.trouverActifsDuMedecinEntre(medecinId, debut, fin, StatutRendezVous.actifs())
				.stream().map(RendezVousResponse::depuis).toList();

		return new AgendaMedecinResponse(fuseauClinique.getId(), debutJour.toString(),
				finJourIncluse.toString(), vueNormalisee, liste);
	}

	private LocalDate lireDate(String date) {
		if (date == null || date.isBlank()) {
			return LocalDate.now(horloge.withZone(fuseauClinique));
		}
		try {
			return LocalDate.parse(date.trim());
		} catch (DateTimeParseException e) {
			throw new ExceptionMetier(null,
					"Date invalide : utilisez le format AAAA-MM-JJ");
		}
	}

	private static String lireVue(String vue) {
		if (vue == null || vue.isBlank()) {
			return "SEMAINE";
		}
		String valeur = vue.trim().toUpperCase(Locale.ROOT);
		if (!valeur.equals("JOUR") && !valeur.equals("SEMAINE")) {
			throw new ExceptionMetier(null, "Vue invalide : utilisez JOUR ou SEMAINE");
		}
		return valeur;
	}
}
