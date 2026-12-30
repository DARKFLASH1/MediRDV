package com.medirdv.dto;

import com.medirdv.entity.RendezVous;

/**
 * Rendez-vous renvoyé au patient (P4, P7) : médecin, spécialité, horaires en
 * instants UTC (RG-13, le client les affiche en heure locale), motif et
 * statut. L'email des comptes n'y figure jamais (RG-12).
 *
 * @param id           Identifiant du rendez-vous.
 * @param medecinId    Identifiant du médecin.
 * @param nomMedecin   Nom du médecin.
 * @param prenomMedecin Prénom du médecin.
 * @param specialite   Nom de la spécialité.
 * @param patientId    Identifiant du patient.
 * @param nomPatient   Nom du patient.
 * @param prenomPatient Prénom du patient.
 * @param telephonePatient Téléphone du patient (visible par le personnel soignant).
 * @param debut        Début, instant UTC ISO-8601.
 * @param fin          Fin, instant UTC ISO-8601.
 * @param statut       Statut (RESERVE, CONFIRME, …).
 * @param motif        Motif de consultation.
 */
public record RendezVousResponse(Long id, Long medecinId, String nomMedecin, String prenomMedecin,
		String specialite, Long patientId, String nomPatient, String prenomPatient,
		String telephonePatient, String debut, String fin, String statut, String motif) {

	public static RendezVousResponse depuis(RendezVous rendezVous) {
		var medecin = rendezVous.getMedecin();
		var compteMedecin = medecin.getUtilisateur();
		var patient = rendezVous.getPatient().getUtilisateur();
		return new RendezVousResponse(rendezVous.getId(), medecin.getId(), compteMedecin.getNom(),
				compteMedecin.getPrenom(), medecin.getSpecialite().getNom(), patient.getId(),
				patient.getNom(), patient.getPrenom(), rendezVous.getPatient().getTelephone(),
				rendezVous.getDebut().toString(), rendezVous.getFin().toString(),
				rendezVous.getStatut().name(), rendezVous.getMotif());
	}
}
