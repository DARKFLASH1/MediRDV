package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Spécialité de la clinique (A3, sprint S3) : le catalogue choisi par
 * l'administrateur et réutilisé à la création des médecins (A1) et au filtre
 * de recherche des patients (P2).
 *
 * RG-11 : le nom est unique quelle que soit la casse — garanti par l'index
 * {@code ux_specialite_nom} sur {@code lower(nom)}, vérifié ici pour un
 * message clair.
 */
@Entity
@Table(name = "specialite")
public class Specialite {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String nom;

	protected Specialite() {
		// Requis par JPA
	}

	public Specialite(String nom) {
		this.nom = nom;
	}

	public Long getId() {
		return id;
	}

	public String getNom() {
		return nom;
	}

	public void setNom(String nom) {
		this.nom = nom;
	}
}
