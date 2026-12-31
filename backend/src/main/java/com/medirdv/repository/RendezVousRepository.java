package com.medirdv.repository;

import com.medirdv.entity.RendezVous;
import com.medirdv.entity.StatutRendezVous;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RendezVousRepository extends JpaRepository<RendezVous, Long> {

	/**
	 * Chevauchement actif pour un médecin (RG-01) : vérification applicative
	 * pour un message clair, avant la garantie de la contrainte d'exclusion.
	 * Deux intervalles {@code [debut, fin[} se chevauchent si
	 * {@code debut < fin2 && fin > debut2}.
	 */
	@Query("SELECT CASE WHEN COUNT(r) > 0 THEN TRUE ELSE FALSE END FROM RendezVous r "
			+ "WHERE r.medecin.id = :medecinId AND r.statut IN :statuts "
			+ "AND r.debut < :fin AND r.fin > :debut")
	boolean existeChevauchementMedecin(@Param("medecinId") Long medecinId,
			@Param("debut") Instant debut, @Param("fin") Instant fin,
			@Param("statuts") Collection<StatutRendezVous> statuts);

	/**
	 * Chevauchement actif pour un patient, quel que soit le médecin (RG-03).
	 */
	@Query("SELECT CASE WHEN COUNT(r) > 0 THEN TRUE ELSE FALSE END FROM RendezVous r "
			+ "WHERE r.patient.utilisateurId = :patientId AND r.statut IN :statuts "
			+ "AND r.debut < :fin AND r.fin > :debut")
	boolean existeChevauchementPatient(@Param("patientId") Long patientId,
			@Param("debut") Instant debut, @Param("fin") Instant fin,
			@Param("statuts") Collection<StatutRendezVous> statuts);

	/**
	 * Rendez-vous du médecin qui chevauchent la fenêtre demandée (RG-05) :
	 * utilisés par le port {@code RendezVousActifs} pour retirer les créneaux
	 * occupés.
	 */
	@Query("SELECT r FROM RendezVous r WHERE r.medecin.id = :medecinId "
			+ "AND r.statut IN :statuts AND r.debut < :fin AND r.fin > :debut "
			+ "ORDER BY r.debut")
	List<RendezVous> trouverActifsDuMedecin(@Param("medecinId") Long medecinId,
			@Param("debut") Instant debut, @Param("fin") Instant fin,
			@Param("statuts") Collection<StatutRendezVous> statuts);

	/**
	 * Rendez-vous actifs d'un médecin dont l'intervalle recoupe la fenêtre
	 * demandée (agenda M2, RG-12, RG-13). Les relations nécessaires au DTO
	 * sont chargées en une seule requête (open-in-view désactivé).
	 */
	@Query("SELECT r FROM RendezVous r "
			+ "JOIN FETCH r.medecin m JOIN FETCH m.utilisateur "
			+ "JOIN FETCH m.specialite "
			+ "JOIN FETCH r.patient p JOIN FETCH p.utilisateur "
			+ "WHERE m.id = :medecinId AND r.statut IN :statuts "
			+ "AND r.debut < :fin AND r.fin > :debut ORDER BY r.debut")
	List<RendezVous> trouverActifsDuMedecinEntre(@Param("medecinId") Long medecinId,
			@Param("debut") Instant debut, @Param("fin") Instant fin,
			@Param("statuts") Collection<StatutRendezVous> statuts);

	/**
	 * Tous les rendez-vous recouvrant la fenêtre demandée, tous statuts
	 * confondus, pour le tableau du jour du secrétariat (SE1). Le filtre
	 * médecin est optionnel ({@code null} = tous les médecins, RG-12 : le
	 * secrétariat gère leurs rendez-vous) ; les relations nécessaires au DTO
	 * sont chargées en une seule requête (open-in-view désactivé).
	 */
	@Query("SELECT r FROM RendezVous r "
			+ "JOIN FETCH r.medecin m JOIN FETCH m.utilisateur "
			+ "JOIN FETCH m.specialite "
			+ "JOIN FETCH r.patient p JOIN FETCH p.utilisateur "
			+ "WHERE r.debut < :fin AND r.fin > :debut "
			+ "AND (:medecinId IS NULL OR m.id = :medecinId) "
			+ "AND r.statut IN :statuts ORDER BY r.debut")
	List<RendezVous> trouverDuJourEntre(@Param("debut") Instant debut, @Param("fin") Instant fin,
			@Param("statuts") Collection<StatutRendezVous> statuts,
			@Param("medecinId") Long medecinId);

	/**
	 * Tous les rendez-vous d'un patient (P7, RG-12), avec le médecin, sa
	 * spécialité et son compte, ainsi que le patient et son compte déjà
	 * chargés : la réponse DTO peut être construite hors session JPA
	 * ({@code open-in-view} désactivé).
	 */
	@Query("SELECT r FROM RendezVous r "
			+ "JOIN FETCH r.medecin m JOIN FETCH m.utilisateur "
			+ "JOIN FETCH m.specialite "
			+ "JOIN FETCH r.patient p JOIN FETCH p.utilisateur "
			+ "WHERE p.utilisateurId = :patientId ORDER BY r.debut")
	List<RendezVous> trouverParPatient(@Param("patientId") Long patientId);
}
