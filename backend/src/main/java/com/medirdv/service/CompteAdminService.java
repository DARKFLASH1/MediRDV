package com.medirdv.service;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Création de comptes secrétaires par un administrateur (A2, sprint S2).
 * Les comptes médecins (A1) sont portés par {@link MedecinService} : mêmes
 * règles, même générateur de mot de passe temporaire.
 *
 * Règles couvertes :
 * - RG-10 : email unique quelle que soit la casse, refusé avant toute écriture
 *   (l'index {@code ux_utilisateur_email} tranche en cas de double soumission) ;
 * - RG-19 : le compte reçoit un mot de passe **temporaire** généré par le
 *   serveur, renvoyé une seule fois à l'administrateur, et marqué comme tel
 *   (`mot_de_passe_temporaire = TRUE`) pour imposer son changement à la
 *   première connexion — le verrou est appliqué par {@code SecurityConfig}
 *   (sprint S3, ADR 0004) ;
 * - RG-20 : le mot de passe généré fait au moins 8 caractères.
 *
 * Le mot de passe en clair ne quitte ce service que dans la réponse : il n'est
 * ni journalisé, ni stocké (seul le hash BCrypt part en base).
 */
@Service
public class CompteAdminService {

	private static final Logger logger = LoggerFactory.getLogger(CompteAdminService.class);

	private final UtilisateurRepository utilisateurs;
	private final PasswordEncoder encodeurMotsDePasse;
	private final GenerateurMotDePasseTemporaire generateurMotDePasse;

	public CompteAdminService(UtilisateurRepository utilisateurs,
			PasswordEncoder encodeurMotsDePasse,
			GenerateurMotDePasseTemporaire generateurMotDePasse) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.generateurMotDePasse = generateurMotDePasse;
	}

	@Transactional
	public CompteCreeResponse creerSecretaire(CreerSecretaireRequest demande) {
		// RG-10 : refus clair avant d'écrire, même si la base trancherait aussi.
		if (utilisateurs.existeAvecEmailInsensibleACasse(demande.email())) {
			throw new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email");
		}

		String motDePasseTemporaire = generateurMotDePasse.generer();

		var compte = new Utilisateur(
				demande.email(),
				encodeurMotsDePasse.encode(motDePasseTemporaire),
				demande.nom(),
				demande.prenom(),
				RoleUtilisateur.SECRETAIRE,
				true,
				// RG-19 : à changer à la première connexion.
				true);
		utilisateurs.save(compte);

		logger.info("Compte secrétaire créé : id={}, email={}, rôle=SECRETAIRE (mot de passe "
				+ "temporaire généré, non journalisé)", compte.getId(), compte.getEmail());

		return new CompteCreeResponse(compte.getId(), compte.getEmail(), compte.getNom(),
				compte.getPrenom(), compte.getRole().name(), motDePasseTemporaire);
	}
}
