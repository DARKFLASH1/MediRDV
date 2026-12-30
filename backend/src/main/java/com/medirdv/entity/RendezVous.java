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
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * Rendez-vous d'un patient chez un médecin (P4, sprint S4), sur l'intervalle
 * {@code [debut, fin[} stocké en UTC (RG-13).
 *
 * Les doubles réservations sont empêchées par les contraintes d'exclusion
 * PostgreSQL {@code ex_rdv_medecin_chevauchement} (RG-01) et
 * {@code ex_rdv_patient_chevauchement} (RG-03), voir ADR 0001. La colonne
 * {@code version} sert au verrouillage optimiste des modifications d'une
 * même ligne (changement de statut).
 */
@Entity
@Table(name = "rendez_vous")
public class RendezVous {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "medecin_id", nullable = false)
	private Medecin medecin;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "patient_id", nullable = false)
	private Patient patient;

	/** Début du rendez-vous, en UTC (RG-13). */
	@Column(nullable = false)
	private Instant debut;

	/** Fin stockée : la durée de consultation peut changer (RG-09). */
	@Column(nullable = false)
	private Instant fin;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StatutRendezVous statut;

	/** Motif obligatoire, 255 caractères maximum (RG-14). */
	@Column(nullable = false, length = 255)
	private String motif;

	@Version
	@Column(nullable = false)
	private Integer version;

	/** Généré par la base ({@code DEFAULT now()}), jamais modifié après création. */
	@Column(name = "cree_le", nullable = false, insertable = false, updatable = false)
	private Instant creeLe;

	protected RendezVous() {
		// Requis par JPA
	}

	public RendezVous(Medecin medecin, Patient patient, Instant debut, Instant fin, String motif,
			StatutRendezVous statut) {
		this.medecin = medecin;
		this.patient = patient;
		this.debut = debut;
		this.fin = fin;
		this.motif = motif;
		this.statut = statut;
	}

	public Long getId() {
		return id;
	}

	public Medecin getMedecin() {
		return medecin;
	}

	public Patient getPatient() {
		return patient;
	}

	public Instant getDebut() {
		return debut;
	}

	public Instant getFin() {
		return fin;
	}

	public StatutRendezVous getStatut() {
		return statut;
	}

	public String getMotif() {
		return motif;
	}

	public Integer getVersion() {
		return version;
	}

	public Instant getCreeLe() {
		return creeLe;
	}

	/** Change le statut ; la transition elle-même est validée par le service (RG-04). */
	public void changerStatut(StatutRendezVous nouveauStatut) {
		this.statut = nouveauStatut;
	}
}
