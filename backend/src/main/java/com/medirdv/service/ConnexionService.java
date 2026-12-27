package com.medirdv.service;

import com.medirdv.dto.ConnexionRequest;
import com.medirdv.dto.TokenResponse;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.EchecAuthentification;
import com.medirdv.repository.UtilisateurRepository;
import com.medirdv.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Connexion (P1, sprint S2).
 *
 * Règles couvertes :
 * - l'accès est refusé **sans préciser lequel des deux champs est faux** :
 *   email inconnu et mauvais mot de passe produisent exactement le même
 *   message et le même statut (401) ;
 * - RG-17 : un compte désactivé ne peut plus se connecter, même avec les bons
 *   identifiants.
 */
@Service
public class ConnexionService {

	private static final String MESSAGE_IDENTIFIANTS_INVALIDES = "Email ou mot de passe incorrect";

	private final UtilisateurRepository utilisateurs;
	private final PasswordEncoder encodeurMotsDePasse;
	private final JwtService jwtService;

	public ConnexionService(UtilisateurRepository utilisateurs, PasswordEncoder encodeurMotsDePasse,
			JwtService jwtService) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.jwtService = jwtService;
	}

	public TokenResponse connecter(ConnexionRequest demande) {
		Utilisateur utilisateur = utilisateurs
				.findByEmailInsensibleACasse(demande.email())
				// Même message que pour un mot de passe faux : on ne révèle pas
				// si l'email existe (critère d'acceptation P1).
				.orElseThrow(() -> new EchecAuthentification(MESSAGE_IDENTIFIANTS_INVALIDES));

		if (!encodeurMotsDePasse.matches(demande.motDePasse(), utilisateur.getMotDePasseHash())) {
			throw new EchecAuthentification(MESSAGE_IDENTIFIANTS_INVALIDES);
		}

		// RG-17 : le mot de passe est bon, on peut donc expliquer le refus —
		// l'utilisateur a déjà prouvé qu'il connaissait le secret.
		if (!utilisateur.isActif()) {
			throw new EchecAuthentification("Votre compte a été désactivé", "RG-17");
		}

		String jeton = jwtService.generer(utilisateur);
		return TokenResponse.bearer(jeton, jwtService.getDureeValiditeSecondes(),
				utilisateur.getRole().name(), utilisateur.getNom(), utilisateur.getPrenom(),
				utilisateur.isMotDePasseTemporaire());
	}
}
