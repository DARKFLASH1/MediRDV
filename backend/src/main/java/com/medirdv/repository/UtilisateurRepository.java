package com.medirdv.repository;

import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

	/**
	 * Recherche par email en ignorant la casse (RG-10). L'expression
	 * {@code lower()} correspond exactement à l'index unique
	 * {@code ux_utilisateur_email} de la migration V2 : la requête l'utilise
	 * donc au lieu de parcourir la table.
	 */
	@Query("SELECT u FROM Utilisateur u WHERE lower(u.email) = lower(:email)")
	Optional<Utilisateur> findByEmailInsensibleACasse(@Param("email") String email);

	/** Pré-existence d'un compte pour cet email, quelle que soit sa casse (RG-10). */
	@Query("SELECT CASE WHEN COUNT(u) > 0 THEN TRUE ELSE FALSE END FROM Utilisateur u "
			+ "WHERE lower(u.email) = lower(:email)")
	boolean existeAvecEmailInsensibleACasse(@Param("email") String email);

	/** Pré-existence d'un compte avec le rôle donné (ex. premier ADMIN au démarrage). */
	@Query("SELECT CASE WHEN COUNT(u) > 0 THEN TRUE ELSE FALSE END FROM Utilisateur u "
			+ "WHERE u.role = :role")
	boolean existeAvecRole(@Param("role") RoleUtilisateur role);

	/**
	 * Tous les comptes de la clinique pour l'espace admin (A4) : la liste
	 * sert à désactiver/réactiver, donc les comptes désactivés y figurent
	 * aussi — c'est par là qu'on les retrouve pour les réactiver.
	 */
	@Query("SELECT u FROM Utilisateur u ORDER BY u.nom, u.prenom")
	List<Utilisateur> listerTout();
}
