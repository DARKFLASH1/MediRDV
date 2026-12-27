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
 * En S3 aucun rendez-vous n'existe encore — la table {@code rendez_vous}
 * arrive en S4 (issue #15) : l'implémentation est {@link AucunRendezVous},
 * qui ne renvoie rien parce qu'il n'y a rien à retirer. Le filtrage lui-même
 * est testé en unitaire dans {@link ProfilMedecinServiceTest} ; l'implémentation
 * réelle sera testée en intégration avec S4 (ADR 0005).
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
