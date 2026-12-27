package com.medirdv.service;

import com.medirdv.dto.InscriptionRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.entity.Patient;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.PatientRepository;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inscription d'un patient (P1, sprint S2).
 *
 * Règles couvertes :
 * - RG-10 : email unique, indépendamment de la casse — vérifié ici pour un
 *   message clair, garanti par l'index {@code ux_utilisateur_email} en base ;
 * - RG-20 : mot de passe d'au moins 8 caractères — contrainte du DTO
 *   {@link InscriptionRequest}, rappelée par le test du contrôleur ;
 * - l'inscription connecte immédiatement : le jeton est renvoyé avec le compte.
 */
@Service
public class InscriptionService {

	private final UtilisateurRepository utilisateurs;
	private final PatientRepository patients;
	private final PasswordEncoder encodeurMotsDePasse;
	private final JwtService jwtService;

	public InscriptionService(UtilisateurRepository utilisateurs, PatientRepository patients,
			PasswordEncoder encodeurMotsDePasse, JwtService jwtService) {
		this.utilisateurs = utilisateurs;
		this.patients = patients;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.jwtService = jwtService;
	}

	@Transactional
	public TokenResponse inscrire(InscriptionRequest demande) {
		// RG-10 : on refuse avant d'écrire, avec un message lisible. En cas de
		// double soumission simultanée, l'index unique de la base tranchera
		// (voir ApiExceptionHandler).
		if (utilisateurs.existeAvecEmailInsensibleACasse(demande.email())) {
			throw new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email");
		}

		var patient = new Utilisateur(
				demande.email(),
				encodeurMotsDePasse.encode(demande.motDePasse()),
				demande.nom(),
				demande.prenom(),
				RoleUtilisateur.PATIENT,
				true,
				false);
		utilisateurs.save(patient);

		patients.save(new Patient(patient, demande.telephone()));

		return nouvelleConnexion(patient);
	}

	private TokenResponse nouvelleConnexion(Utilisateur utilisateur) {
		String jeton = jwtService.generer(utilisateur);
		return TokenResponse.bearer(jeton, jwtService.getDureeValiditeSecondes(),
				utilisateur.getRole().name(), utilisateur.getNom(), utilisateur.getPrenom(),
				// Un patient change son mot de passe lui-même : jamais verrouillé.
				utilisateur.isMotDePasseTemporaire());
	}
}
