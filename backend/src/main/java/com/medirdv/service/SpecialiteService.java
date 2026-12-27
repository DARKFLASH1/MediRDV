package com.medirdv.service;

import com.medirdv.dto.SpecialiteRequest;
import com.medirdv.dto.SpecialiteResponse;
import com.medirdv.entity.Specialite;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.SpecialiteRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catalogue des spécialités de la clinique (A3, sprint S3).
 *
 * Règles couvertes :
 * - RG-11 : nom unique quelle que soit la casse (garanti par l'index
 *   {@code ux_specialite_nom}, vérifié ici pour un message clair) ;
 * - RG-11 : une spécialité rattachée à au moins un médecin ne peut pas être
 *   supprimée — ici un décompte avant écriture, et {@code ON DELETE RESTRICT}
 *   en base pour la double soumission concurrente.
 */
@Service
public class SpecialiteService {

	private final SpecialiteRepository specialites;

	public SpecialiteService(SpecialiteRepository specialites) {
		this.specialites = specialites;
	}

	@Transactional(readOnly = true)
	public List<SpecialiteResponse> lister() {
		return specialites.findAllByOrderByNomAsc().stream()
				.map(s -> new SpecialiteResponse(s.getId(), s.getNom()))
				.toList();
	}

	@Transactional
	public SpecialiteResponse creer(SpecialiteRequest demande) {
		if (specialites.existeAvecNomInsensibleACasse(demande.nom())) {
			throw new ExceptionMetier("RG-11", "Une spécialité existe déjà avec ce nom");
		}
		var enregistree = specialites.save(new Specialite(demande.nom()));
		return new SpecialiteResponse(enregistree.getId(), enregistree.getNom());
	}

	@Transactional
	public SpecialiteResponse renommer(Long id, SpecialiteRequest demande) {
		var specialite = trouver(id);
		// Contrôle en excluant la spécialité elle-même : se renommer sans
		// changer n'est pas un doublon.
		if (specialites.existeAvecNomInsensibleACasseSauf(demande.nom(), id)) {
			throw new ExceptionMetier("RG-11", "Une spécialité existe déjà avec ce nom");
		}
		specialite.setNom(demande.nom());
		return new SpecialiteResponse(specialite.getId(), specialite.getNom());
	}

	@Transactional
	public void supprimer(Long id) {
		var specialite = trouver(id);
		long medecins = specialites.compterMedecins(id);
		if (medecins > 0) {
			throw new ExceptionMetier("RG-11",
					"Cette spécialité est rattachée à " + medecins
							+ " médecin(s) : suppression impossible");
		}
		specialites.delete(specialite);
	}

	private Specialite trouver(Long id) {
		return specialites.findById(id)
				.orElseThrow(() -> new RessourceIntrouvable("Spécialité introuvable"));
	}
}
