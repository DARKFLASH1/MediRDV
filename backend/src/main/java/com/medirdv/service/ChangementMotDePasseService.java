package com.medirdv.service;

import com.medirdv.dto.ChangerMotDePasseRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.JwtService;
import com.medirdv.security.UtilisateurConnecte;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changement du mot de passe d'un compte connecté (RG-19, sprint S3).
 *
 * Règles couvertes :
 * - RG-19 : c'est ce service qui lève le verrou — il remplace le hash et
 *   repasse {@code mot_de_passe_temporaire} à FALSE, en une seule écriture
 *   (méthode {@link com.medirdv.entity.Utilisateur#changerMotDePasse}) ;
 * - le mot de passe actuel est exigé : un jeton volé ne suffit pas à
 *   prendre la main sur le compte ;
 * - RG-20 : le nouveau mot de passe fait au moins 8 caractères (validation
 *   sur le DTO) ;
 * - le mot de passe en clair ne franchit jamais cette frontière : seul son
 *   hash est écrit, jamais journalisé.
 *
 * Le service renvoie un **nouveau** jeton : le verrou se lit dans une claim du
 * jeton (ADR 0004), et un jeton reste immuable — sans réémission, l'ancien
 * porterait encore « temporaire » et le compte resterait bloqué.
 */
@Service
public class ChangementMotDePasseService {

	private final UtilisateurRepository utilisateurs;
	private final PasswordEncoder encodeurMotsDePasse;
	private final JwtService jwtService;

	public ChangementMotDePasseService(UtilisateurRepository utilisateurs,
			PasswordEncoder encodeurMotsDePasse, JwtService jwtService) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.jwtService = jwtService;
	}

	/** Remplace le mot de passe et renvoie un jeton propre (verrou levé). */
	@Transactional
	public TokenResponse changerMotDePasse(UtilisateurConnecte connecte,
			ChangerMotDePasseRequest demande) {
		var compte = utilisateurs.findById(connecte.id())
				.orElseThrow(() -> new EchecAuthentification("Authentification requise"));

		if (!encodeurMotsDePasse.matches(demande.motDePasseActuel(), compte.getMotDePasseHash())) {
			throw new ExceptionMetier(null, "Le mot de passe actuel est incorrect");
		}

		if (demande.nouveauMotDePasse().equals(demande.motDePasseActuel())) {
			throw new ExceptionMetier(null,
					"Le nouveau mot de passe doit être différent de l'actuel");
		}

		// Le hash remplace l'ancien et le verrou RG-19 tombe dans la foulée.
		compte.changerMotDePasse(encodeurMotsDePasse.encode(demande.nouveauMotDePasse()));
		utilisateurs.save(compte);

		// Nouveau jeton : la claim « temporaire » est réévaluée à l'émission.
		String jeton = jwtService.generer(compte);
		return TokenResponse.bearer(jeton, jwtService.getDureeValiditeSecondes(),
				compte.getRole().name(), compte.getNom(), compte.getPrenom(),
				compte.isMotDePasseTemporaire());
	}
}
