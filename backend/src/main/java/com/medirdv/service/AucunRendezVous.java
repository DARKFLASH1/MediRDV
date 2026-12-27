package com.medirdv.service;

import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Implémentation du port {@link RendezVousActifs} pour le sprint S3 : la
 * table {@code rendez_vous} n'existe pas encore (migration de S4, issue #15),
 * donc aucun rendez-vous ne peut occuper un créneau — le calcul renvoie tous
 * les créneaux des disponibilités.
 *
 * Ce n'est pas un « vide » par négligence : en S3, afficher un créneau pris
 * est impossible puisqu'on ne peut pas en prendre. L'ADR 0005 trace le
 * remplacement : l'issue #15 supprimera cette classe au profit d'une
 * interrogation réelle de la base.
 */
@Component
public class AucunRendezVous implements RendezVousActifs {

	@Override
	public List<Periode> parMedecin(Long medecinId, Instant debut, Instant fin) {
		return List.of();
	}
}
