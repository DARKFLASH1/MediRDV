package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * Données propres aux patients (P1) : pour l'instant le numéro de téléphone
 * exigé par le formulaire d'inscription. Relation 1-1 stricte avec
 * {@link Utilisateur} : la clé primaire du patient <em>est</em> l'identifiant de
 * l'utilisateur ({@code @MapsId}), conformément au modèle de données §4.
 */
@Entity
@Table(name = "patient")
public class Patient {

	@Id
	private Long utilisateurId;

	@OneToOne
	@MapsId
	@JoinColumn(name = "utilisateur_id")
	private Utilisateur utilisateur;

	@Column(nullable = false, length = 20)
	private String telephone;

	protected Patient() {
		// Requis par JPA
	}

	public Patient(Utilisateur utilisateur, String telephone) {
		this.utilisateur = utilisateur;
		this.telephone = telephone;
	}

	public Long getUtilisateurId() {
		return utilisateurId;
	}

	public Utilisateur getUtilisateur() {
		return utilisateur;
	}

	public String getTelephone() {
		return telephone;
	}
}
