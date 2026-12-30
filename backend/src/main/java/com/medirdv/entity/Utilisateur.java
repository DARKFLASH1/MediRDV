package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Tout compte qui se connecte, quel que soit son rôle (RG-10, RG-12, RG-17,
 * RG-19, RG-20). Table commune : email, hash du mot de passe et statut actif
 * sont partagés par les quatre rôles. Les patients ont une ligne {@link Patient}
 * en relation 1-1 ; les secrétaires et administrateurs n'ont pas de table propre.
 */
@Entity
@Table(name = "utilisateur")
public class Utilisateur {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Email tel que saisi, mais l'unicité porte sur {@code lower(email)} (RG-10). */
	@Column(nullable = false, length = 255)
	private String email;

	/** Hash BCrypt : le mot de passe en clair n'est jamais stocké (RG-20). */
	@Column(name = "mot_de_passe_hash", nullable = false, length = 100)
	private String motDePasseHash;

	@Column(nullable = false, length = 100)
	private String nom;

	@Column(nullable = false, length = 100)
	private String prenom;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private RoleUtilisateur role;

	/** {@code FALSE} = compte désactivé, ne peut plus se connecter (RG-17). */
	@Column(nullable = false)
	private boolean actif;

	/** {@code TRUE} = mot de passe temporaire à changer à la 1re connexion (RG-19). */
	@Column(name = "mot_de_passe_temporaire", nullable = false)
	private boolean motDePasseTemporaire;

	/** Généré par la base ({@code DEFAULT now()}), jamais modifié après création. */
	@Column(name = "cree_le", nullable = false, insertable = false, updatable = false)
	private Instant creeLe;

	protected Utilisateur() {
		// Requis par JPA
	}

	public Utilisateur(String email, String motDePasseHash, String nom, String prenom,
			RoleUtilisateur role, boolean actif, boolean motDePasseTemporaire) {
		this.email = email;
		this.motDePasseHash = motDePasseHash;
		this.nom = nom;
		this.prenom = prenom;
		this.role = role;
		this.actif = actif;
		this.motDePasseTemporaire = motDePasseTemporaire;
	}

	public Long getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getMotDePasseHash() {
		return motDePasseHash;
	}

	public String getNom() {
		return nom;
	}

	public String getPrenom() {
		return prenom;
	}

	public RoleUtilisateur getRole() {
		return role;
	}

	public boolean isActif() {
		return actif;
	}

	/**
	 * Active ou désactive le compte (RG-17) : un compte désactivé n'est jamais
	 * supprimé — ses rendez-vous et leur historique restent consultables.
	 * C'est {@code CompteAdminService} qui décide, les refus (propre compte,
	 * rendez-vous à venir) sont traités avant d'appeler ce setter.
	 *
	 * @param actif {@code false} = désactivé, ne peut plus se connecter.
	 */
	public void setActif(boolean actif) {
		this.actif = actif;
	}

	public boolean isMotDePasseTemporaire() {
		return motDePasseTemporaire;
	}

	/**
	 * Remplace le hash du mot de passe et lève le verrou de première
	 * connexion (RG-19) : les deux changent ensemble, on ne peut pas avoir un
	 * nouveau mot de passe toujours marqué « temporaire ».
	 *
	 * @param nouveauHash Hash BCrypt du nouveau mot de passe (jamais le clair).
	 */
	public void changerMotDePasse(String nouveauHash) {
		this.motDePasseHash = nouveauHash;
		this.motDePasseTemporaire = false;
	}

	public Instant getCreeLe() {
		return creeLe;
	}
}
