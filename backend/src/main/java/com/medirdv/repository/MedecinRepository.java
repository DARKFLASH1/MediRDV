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

	/**
	 * Catalogue public (P2, RG-17) : seuls les médecins dont le compte est
	 * actif. Un médecin désactivé n'apparaît plus dans la recherche.
	 */
	@Query("SELECT m FROM Medecin m JOIN FETCH m.utilisateur u "
			+ "JOIN FETCH m.specialite s WHERE u.actif = TRUE ORDER BY u.nom, u.prenom")
	List<Medecin> listerActifsAvecCompte();
}
