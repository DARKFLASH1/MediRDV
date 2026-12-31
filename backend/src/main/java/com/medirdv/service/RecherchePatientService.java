package com.medirdv.service;

import com.medirdv.dto.PatientResumeResponse;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.PatientRepository;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recherche de patient par le secrétariat (SE5, sprint S5) : retrouver
 * l'appelant par son nom, son prénom ou son email avant de réserver pour lui.
 *
 * Règles couvertes :
 * - SE5 / point ouvert 3 : un patient sans compte n'existe pas en base — la
 *   recherche ne le trouve pas et la secrétaire doit d'abord lui demander de
 *   créer son compte ;
 * - RG-12 : la réponse ne contient que des données de contact (nom, prénom,
 *   email, téléphone), jamais de donnée de compte (mot de passe, rôle,
 *   statut) ;
 * - résultat borné (20 patients) pour rester lisible.
 */
@Service
public class RecherchePatientService {

	/** Terme minimum : une lettre isolée renverrait la moitié du fichier. */
	static final int LONGUEUR_MIN_TERME = 2;

	static final int LIMITE_RESULTATS = 20;

	private final PatientRepository patients;

	public RecherchePatientService(PatientRepository patients) {
		this.patients = patients;
	}

	/**
	 * Liste les patients dont le nom, le prénom ou l'email contient le terme
	 * saisi, sans tenir compte de la casse.
	 *
	 * @param terme Texte saisi par la secrétaire ; moins de 2 caractères
	 *              (après rognage) est refusé.
	 */
	@Transactional(readOnly = true)
	public List<PatientResumeResponse> rechercher(String terme) {
		if (terme == null || terme.trim().length() < LONGUEUR_MIN_TERME) {
			throw new ExceptionMetier(null,
					"Saisissez au moins " + LONGUEUR_MIN_TERME
							+ " caractères pour rechercher un patient (nom ou email)");
		}
		return patients.rechercher(terme.trim(), Pageable.ofSize(LIMITE_RESULTATS)).stream()
				.map(PatientResumeResponse::depuis).toList();
	}
}
