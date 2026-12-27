package com.medirdv.repository;

import com.medirdv.entity.Specialite;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpecialiteRepository extends JpaRepository<Specialite, Long> {

	/** Toutes les spécialités, par ordre alphabétique (affichage). */
	List<Specialite> findAllByOrderByNomAsc();

	/** Recherche insensible à la casse (RG-11). */
	Optional<Specialite> findByNomIgnoreCase(String nom);

	/** Pré-existence du nom, quelle que soit la casse (RG-11). */
	@Query("SELECT CASE WHEN COUNT(s) > 0 THEN TRUE ELSE FALSE END FROM Specialite s "
			+ "WHERE lower(s.nom) = lower(:nom)")
	boolean existeAvecNomInsensibleACasse(@Param("nom") String nom);

	/**
	 * Unicité du nom à la modification : le nom courant de la spécialité est
	 * exclu du contrôle (RG-11, « renommer vers son propre nom » est valable).
	 */
	@Query("SELECT CASE WHEN COUNT(s) > 0 THEN TRUE ELSE FALSE END FROM Specialite s "
		+ "WHERE lower(s.nom) = lower(:nom) AND s.id <> :id")
	boolean existeAvecNomInsensibleACasseSauf(@Param("nom") String nom, @Param("id") Long id);

	/**
	 * Nombre de médecins rattachés (RG-11). Requête native sur la table
	 * {@code medecin}, qui n'a pas encore d'entité JPA (elle arrive avec
	 * l'issue #11) : la table existe pour la contrainte {@code ON DELETE
	 * RESTRICT} de cette migration.
	 */
	@Query(value = "SELECT COUNT(*) FROM medecin WHERE specialite_id = :id", nativeQuery = true)
	long compterMedecins(@Param("id") Long id);
}
