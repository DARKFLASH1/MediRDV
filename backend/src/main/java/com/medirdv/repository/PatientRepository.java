package com.medirdv.repository;

import com.medirdv.entity.Patient;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientRepository extends JpaRepository<Patient, Long> {

	/**
	 * Recherche d'un patient par nom, prénom ou email, sans tenir compte de la
	 * casse (SE5, sprint S5) : la secrétaire retrouve l'appelant par son nom
	 * ou son adresse. Résultats bornés par {@code pageable} pour ne pas
	 * renvoyer le fichier entier.
	 */
	@Query("""
			SELECT p FROM Patient p JOIN p.utilisateur u
			WHERE lower(u.nom) LIKE lower(concat('%', :terme, '%'))
			   OR lower(u.prenom) LIKE lower(concat('%', :terme, '%'))
			   OR lower(u.email) LIKE lower(concat('%', :terme, '%'))
			ORDER BY u.nom, u.prenom""")
	List<Patient> rechercher(@Param("terme") String terme, Pageable pageable);
}
