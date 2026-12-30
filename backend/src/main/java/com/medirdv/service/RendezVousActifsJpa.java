package com.medirdv.service;

import com.medirdv.entity.StatutRendezVous;
import com.medirdv.repository.RendezVousRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Implémentation du port {@link RendezVousActifs} sur la table
 * {@code rendez_vous} (issue #15) : seuls les statuts actifs
 * (RESERVE, CONFIRME, ARRIVE) occupent un créneau ; un rendez-vous annulé
 * libère donc immédiatement le créneau (RG-05). Remplace le bouchon
 * {@code AucunRendezVous} du sprint S3.
 */
@Component
public class RendezVousActifsJpa implements RendezVousActifs {

	private final RendezVousRepository rendezVous;

	public RendezVousActifsJpa(RendezVousRepository rendezVous) {
		this.rendezVous = rendezVous;
	}

	@Override
	public List<Periode> parMedecin(Long medecinId, Instant debut, Instant fin) {
		return rendezVous.trouverActifsDuMedecin(medecinId, debut, fin,
				StatutRendezVous.actifs()).stream()
				.map(rendezVous -> new Periode(rendezVous.getDebut(), rendezVous.getFin()))
				.toList();
	}
}
