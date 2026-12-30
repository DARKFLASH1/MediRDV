package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Ligne du journal des changements de statut d'un rendez-vous (RG-16).
 * En ajout seul : on ne modifie ni ne supprime jamais une ligne.
 * La création d'un rendez-vous est la première ligne, avec
 * {@code ancienStatut = null}.
 */
@Entity
@Table(name = "historique_statut")
public class HistoriqueStatut {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "rendez_vous_id", nullable = false)
	private RendezVous rendezVous;

	@Enumerated(EnumType.STRING)
	@Column(name = "ancien_statut", length = 20)
	private StatutRendezVous ancienStatut;

	@Enumerated(EnumType.STRING)
	@Column(name = "nouveau_statut", nullable = false, length = 20)
	private StatutRendezVous nouveauStatut;

	/** Auteur du changement : le patient à la création (RG-16). */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "auteur_id", nullable = false)
	private Utilisateur auteur;

	/** Généré par la base ({@code DEFAULT now()}). */
	@Column(name = "modifie_le", nullable = false, insertable = false, updatable = false)
	private Instant modifieLe;

	protected HistoriqueStatut() {
		// Requis par JPA
	}

	public HistoriqueStatut(RendezVous rendezVous, StatutRendezVous ancienStatut,
			StatutRendezVous nouveauStatut, Utilisateur auteur) {
		this.rendezVous = rendezVous;
		this.ancienStatut = ancienStatut;
		this.nouveauStatut = nouveauStatut;
		this.auteur = auteur;
	}

	public Long getId() {
		return id;
	}

	public RendezVous getRendezVous() {
		return rendezVous;
	}

	public StatutRendezVous getAncienStatut() {
		return ancienStatut;
	}

	public StatutRendezVous getNouveauStatut() {
		return nouveauStatut;
	}

	public Utilisateur getAuteur() {
		return auteur;
	}

	public Instant getModifieLe() {
		return modifieLe;
	}
}
