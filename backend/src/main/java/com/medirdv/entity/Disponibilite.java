package com.medirdv.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalTime;

/**
 * Plage de disponibilité hebdomadaire d'un médecin (M1, sprint S3) : un jour
 * de la semaine et un intervalle d'heures locales (RG-13).
 *
 * Les créneaux proposés aux patients ne sont jamais stockés : on les
 * <strong>calcule</strong> en découpant ces plages selon la durée de
 * consultation du médecin (RG-05, issue #9). Modifier une plage ne touche
 * donc jamais un rendez-vous déjà pris (RG-09).
 */
@Entity
@Table(name = "disponibilite")
public class Disponibilite {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "medecin_id", nullable = false)
	private Medecin medecin;

	/** 1 = lundi … 7 = dimanche (SMALLINT en base, comme dans la migration V4). */
	@Column(name = "jour_semaine", nullable = false)
	private Short jourSemaine;

	/** Heure locale de la clinique (RG-13) : TIME en base. */
	@Column(name = "heure_debut", nullable = false)
	private LocalTime heureDebut;

	@Column(name = "heure_fin", nullable = false)
	private LocalTime heureFin;

	/** Constructeur réservé à JPA. */
	protected Disponibilite() {
	}

	public Disponibilite(Medecin medecin, int jourSemaine, LocalTime heureDebut, LocalTime heureFin) {
		this.medecin = medecin;
		this.jourSemaine = (short) jourSemaine;
		this.heureDebut = heureDebut;
		this.heureFin = heureFin;
	}

	/** Remplace les valeurs de la plage (RG-08 revérifié avant cet appel). */
	public void modifier(int jourSemaine, LocalTime heureDebut, LocalTime heureFin) {
		this.jourSemaine = (short) jourSemaine;
		this.heureDebut = heureDebut;
		this.heureFin = heureFin;
	}

	public Long getId() {
		return id;
	}

	public Medecin getMedecin() {
		return medecin;
	}

	/** Jour en int pour l'API ; stocké en SMALLINT (migration V4). */
	public int getJourSemaine() {
		return jourSemaine;
	}

	public LocalTime getHeureDebut() {
		return heureDebut;
	}

	public LocalTime getHeureFin() {
		return heureFin;
	}
}
