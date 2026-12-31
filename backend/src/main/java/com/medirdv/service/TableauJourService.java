package com.medirdv.service;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.dto.RendezVousResponse;
import com.medirdv.dto.TableauJourResponse;
import com.medirdv.entity.StatutRendezVous;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.RendezVousRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tableau du jour du secrétariat (SE1, sprint S5).
 *
 * Règles couvertes :
 * - RG-12 : le secrétariat voit les rendez-vous de <strong>tous</strong> les
 *   médecins, jamais ceux d'une autre clinique ni les comptes (l'email n'y
 *   figure pas) ;
 * - RG-13 : la date demandée est une date locale du fuseau de la clinique,
 *   convertie en instants UTC pour la requête ;
 * - SE1 : rendez-vous de la journée tous statuts confondus (le secrétariat
 *   doit voir les annulés et les absents), triés par heure, avec un filtre
 *   optionnel par médecin et par statut.
 */
@Service
public class TableauJourService {

	private static final String STATUTS_VALIDES =
			"RESERVE, CONFIRME, ARRIVE, TERMINE, ANNULE ou ABSENT";

	private final RendezVousRepository rendezVous;
	private final MedecinRepository medecins;
	private final ZoneId fuseauClinique;
	private final Clock horloge;

	public TableauJourService(RendezVousRepository rendezVous, MedecinRepository medecins,
			CliniqueProperties clinique, Clock horloge) {
		this.rendezVous = rendezVous;
		this.medecins = medecins;
		this.fuseauClinique = clinique.zone();
		this.horloge = horloge;
	}

	/**
	 * Rendez-vous d'une journée, pour tous les médecins.
	 *
	 * @param date     Date locale {@code AAAA-MM-JJ}, ou {@code null} =
	 *                 aujourd'hui dans le fuseau de la clinique.
	 * @param medecinId Filtre optionnel : un médecin précis ; {@code null} =
	 *                 tous les médecins.
	 * @param statut   Filtre optionnel : un statut précis ; {@code null} =
	 *                 tous les statuts.
	 */
	@Transactional(readOnly = true)
	public TableauJourResponse tableau(String date, Long medecinId, String statut) {
		LocalDate jour = LectureDate.lire(date, fuseauClinique, horloge);
		if (medecinId != null && !medecins.existsById(medecinId)) {
			throw new RessourceIntrouvable("Médecin introuvable");
		}
		StatutRendezVous filtre = lireStatut(statut);

		Instant debut = jour.atStartOfDay(fuseauClinique).toInstant();
		Instant fin = jour.plusDays(1).atStartOfDay(fuseauClinique).toInstant();
		Collection<StatutRendezVous> statuts = filtre == null
				? List.of(StatutRendezVous.values())
				: List.of(filtre);

		List<RendezVousResponse> liste = rendezVous
				.trouverDuJourEntre(debut, fin, statuts, medecinId)
				.stream().map(RendezVousResponse::depuis).toList();

		return new TableauJourResponse(fuseauClinique.getId(), jour.toString(), liste);
	}

	private static StatutRendezVous lireStatut(String statut) {
		if (statut == null || statut.isBlank()) {
			return null;
		}
		try {
			return StatutRendezVous.valueOf(statut.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new ExceptionMetier(null, "Statut invalide : utilisez " + STATUTS_VALIDES);
		}
	}
}
