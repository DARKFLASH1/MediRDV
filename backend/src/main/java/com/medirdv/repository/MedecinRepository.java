package com.medirdv.repository;

import com.medirdv.entity.Medecin;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MedecinRepository extends JpaRepository<Medecin, Long> {

	/**
	 * Liste complète pour l'espace admin (A1) : compte et spécialité sont
	 * chargés avec le profil, une seule requête pour éviter le problème N+1.
	 */
	@Query("SELECT m FROM Medecin m JOIN FETCH m.utilisateur u "
			+ "JOIN FETCH m.specialite s ORDER BY u.nom, u.prenom")
	List<Medecin> listerAvecCompte();
}
