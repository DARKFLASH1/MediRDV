package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Profil professionnel d'un médecin (A1, sprint S3) : spécialité choisie à la
 * création et durée fixe de consultation (décision 6.1-3, 30 min par défaut).
 *
 * La ligne {@code medecin} prolonge la ligne {@code utilisateur} du même
 * identifiant ({@link MapsId}) : le compte porte l'identité et le mot de passe,
 * le profil porte le métier. Le compte n'est jamais dupliqué.
 */
@Entity
@Table(name = "medecin")
public class Medecin {

	/** Identifiant identique à celui du compte {@code utilisateur} (PK = FK). */
	@Id
	private Long id;

	@OneToOne(fetch = FetchType.LAZY)
	@MapsId
	@JoinColumn(name = "utilisateur_id")
	private Utilisateur utilisateur;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "specialite_id", nullable = false)
	private Specialite specialite;

	@Column(name = "duree_consultation_minutes", nullable = false)
	// SMALLINT en base (migration V3, déjà fusionnée : on ne la modifie pas) ;
	// Hibernate compare les types JDBC à la validation, le champ est donc
	// déclaré Short. L'API reste en int : voir getDureeConsultationMinutes().
	private Short dureeConsultationMinutes;

	/** Constructeur réservé à JPA. */
	protected Medecin() {
	}

	public Medecin(Utilisateur utilisateur, Specialite specialite, int dureeConsultationMinutes) {
		this.utilisateur = utilisateur;
		this.specialite = specialite;
		this.dureeConsultationMinutes = (short) dureeConsultationMinutes;
	}

	public Long getId() {
		return id;
	}

	public Utilisateur getUtilisateur() {
		return utilisateur;
	}

	public Specialite getSpecialite() {
		return specialite;
	}

	/** Durée en minutes : exposée en int, la validation (5…480) reste dans SMALLINT. */
	public int getDureeConsultationMinutes() {
		return dureeConsultationMinutes;
	}
}
