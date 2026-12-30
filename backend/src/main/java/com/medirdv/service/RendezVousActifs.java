package com.medirdv.service;

import java.time.Instant;
import java.util.List;

/**
 * Port des rendez-vous <strong>actifs</strong> d'un médecin (RG-05) : le
 * calcul des créneaux libres retire ceux qui en chevauchent un.
 *
 * Le port ne renvoie que les rendez-vous qui occupent réellement l'agenda
 * (RESERVE, CONFIRME, ARRIVE) : un rendez-vous annulé ne figure pas, le
 * créneau réapparaît donc (critère d'acceptation de P3).
 *
 * L'implémentation réelle est {@link RendezVousActifsJpa} (issue #15, S4) :
 * elle interroge la table {@code rendez_vous} sur les seuls statuts actifs.
 * Le filtrage est couvert en unitaire dans {@link ProfilMedecinServiceTest}
 * et en intégration avec la réservation (ADR 0005).
 */
public interface RendezVousActifs {

	/**
	 * Rendez-vous actifs du médecin dont l'intervalle {@code [debut, fin[}
	 * chevauche l'intervalle demandé.
	 *
	 * @param medecinId Médecin propriétaire.
	 * @param debut     Début de la fenêtre consultée (inclus).
	 * @param fin       Fin de la fenêtre consultée (exclue).
	 */
	List<Periode> parMedecin(Long medecinId, Instant debut, Instant fin);
}
