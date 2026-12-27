package com.medirdv.repository;

import com.medirdv.entity.Disponibilite;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DisponibiliteRepository extends JpaRepository<Disponibilite, Long> {

	/** Plages d'un médecin, triées pour l'affichage (jour puis heure). */
	List<Disponibilite> findByMedecinIdOrderByJourSemaineAscHeureDebutAsc(Long medecinId);

	/**
	 * RG-08 : une nouvelle plage ne doit chevaucher aucune plage existante du
	 * même médecin le même jour. Deux intervalles se chevauchent quand
	 * {@code début < fin existante} ET {@code début existant < fin} — des
	 * plages qui se touchent (10:00 fin / 10:00 début) ne se chevauchent pas.
	 */
	@Query("SELECT CASE WHEN COUNT(d) > 0 THEN TRUE ELSE FALSE END FROM Disponibilite d "
			+ "WHERE d.medecin.id = :medecinId AND d.jourSemaine = :jour "
			+ "AND d.heureDebut < :heureFin AND :heureDebut < d.heureFin")
	boolean chevauche(@Param("medecinId") Long medecinId, @Param("jour") int jour,
			@Param("heureDebut") LocalTime heureDebut, @Param("heureFin") LocalTime heureFin);

	/**
	 * Contrôle de chevauchement à la <strong>modification</strong> : la plage
	 * en cours d'édition s'exclut elle-même (se réenregistrer sans changer
	 * n'est pas un chevauchement).
	 */
	@Query("SELECT CASE WHEN COUNT(d) > 0 THEN TRUE ELSE FALSE END FROM Disponibilite d "
			+ "WHERE d.medecin.id = :medecinId AND d.jourSemaine = :jour "
			+ "AND d.heureDebut < :heureFin AND :heureDebut < d.heureFin AND d.id <> :id")
	boolean chevaucheSauf(@Param("medecinId") Long medecinId, @Param("jour") int jour,
			@Param("heureDebut") LocalTime heureDebut, @Param("heureFin") LocalTime heureFin,
			@Param("id") Long id);
}
