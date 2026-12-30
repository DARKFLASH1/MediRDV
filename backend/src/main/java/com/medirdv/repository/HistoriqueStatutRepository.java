package com.medirdv.repository;

import com.medirdv.entity.HistoriqueStatut;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistoriqueStatutRepository extends JpaRepository<HistoriqueStatut, Long> {

	/** Historique d'un rendez-vous, dans l'ordre chronologique (RG-16). */
	List<HistoriqueStatut> findByRendezVousIdOrderByIdAsc(Long rendezVousId);
}
