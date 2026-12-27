package com.medirdv.service;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.UtilisateurRepository;
import java.security.SecureRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Création de comptes par un administrateur (A2, sprint S2 ; A1 au S3).
 *
 * Règles couvertes :
 * - RG-10 : email unique quelle que soit la casse, refusé avant toute écriture
 *   (l'index {@code ux_utilisateur_email} tranche en cas de double soumission) ;
 * - RG-19 : le compte reçoit un mot de passe **temporaire** généré par le
 *   serveur, renvoyé une seule fois à l'administrateur, et marqué comme tel
 *   (`mot_de_passe_temporaire = TRUE`) pour imposer son changement à la
 *   première connexion (application de la contrainte : sprint S3) ;
 * - RG-20 : le mot de passe généré fait au moins 8 caractères.
 *
 * Le mot de passe en clair ne quitte ce service que dans la réponse : il n'est
 * ni journalisé, ni stocké (seul le hash BCrypt part en base).
 */
@Service
public class CompteAdminService {

	private static final Logger logger = LoggerFactory.getLogger(CompteAdminService.class);

	/** Longueur du mot de passe temporaire (≥ 8 exigés par RG-20). */
	private static final int LONGUEUR_MOT_DE_PASSE = 12;

	/**
	 * Alphabet sans caractère ambigu (pas de O/0, I/1/l) : un administrateur
	 * recopie le mot de passe à la main, la lisibilité compte.
	 */
	private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

	private final UtilisateurRepository utilisateurs;
	private final PasswordEncoder encodeurMotsDePasse;
	private final SecureRandom hasard = new SecureRandom();

	public CompteAdminService(UtilisateurRepository utilisateurs,
			PasswordEncoder encodeurMotsDePasse) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
	}

	@Transactional
	public CompteCreeResponse creerSecretaire(CreerSecretaireRequest demande) {
		// RG-10 : refus clair avant d'écrire, même si la base trancherait aussi.
		if (utilisateurs.existeAvecEmailInsensibleACasse(demande.email())) {
			throw new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email");
		}

		String motDePasseTemporaire = genererMotDePasseTemporaire();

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

	/** Génère un mot de passe temporaire d'au moins 8 caractères (RG-20). */
	private String genererMotDePasseTemporaire() {
		var caracteres = new StringBuilder(LONGUEUR_MOT_DE_PASSE);
		for (int i = 0; i < LONGUEUR_MOT_DE_PASSE; i++) {
			caracteres.append(ALPHABET.charAt(hasard.nextInt(ALPHABET.length())));
		}
		return caracteres.toString();
	}
}
