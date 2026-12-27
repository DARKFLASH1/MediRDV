package com.medirdv.config;

import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Premier compte administrateur, profil {@code dev} uniquement (décision de
 * l'issue #7) : sans lui, personne ne pourrait créer les comptes des
 * secrétaires et des médecins (A2, RG-12).
 *
 * L'identifiant vient de l'environnement ({@code ADMIN_EMAIL},
 * {@code ADMIN_PASSWORD}, documentés dans {@code .env.example}) — jamais d'une
 * valeur codée en dur. Si une variable manque, ou si un compte ADMIN existe
 * déjà, l'initialiseur ne fait rien : aucune écriture en prod, et surtout
 * aucun mot de passe par défaut partagé entre les développeurs.
 */
@Component
@Profile("dev")
public class InitialisateurAdmin implements ApplicationRunner {

	/** RG-20 : le mot de passe doit faire au moins 8 caractères. */
	private static final int LONGUEUR_MINIMALE = 8;

	private static final Logger logger = LoggerFactory.getLogger(InitialisateurAdmin.class);

	private final UtilisateurRepository utilisateurs;
	private final PasswordEncoder encodeurMotsDePasse;
	private final String emailAdmin;
	private final String motDePasseAdmin;

	public InitialisateurAdmin(UtilisateurRepository utilisateurs,
			PasswordEncoder encodeurMotsDePasse,
			@Value("${ADMIN_EMAIL:}") String emailAdmin,
			@Value("${ADMIN_PASSWORD:}") String motDePasseAdmin) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.emailAdmin = emailAdmin;
		this.motDePasseAdmin = motDePasseAdmin;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (utilisateurs.existeAvecRole(RoleUtilisateur.ADMIN)) {
			logger.info("Compte administrateur déjà présent : initialisation ignorée");
			return;
		}
		if (emailAdmin == null || emailAdmin.isBlank()) {
			logger.info("ADMIN_EMAIL non renseigné : aucun compte administrateur créé "
					+ "(voir .env.example pour en créer un)");
			return;
		}
		if (motDePasseAdmin == null || motDePasseAdmin.length() < LONGUEUR_MINIMALE) {
			logger.warn("ADMIN_PASSWORD absent ou trop court ({} caractères minimum, RG-20) : "
					+ "compte administrateur non créé", LONGUEUR_MINIMALE);
			return;
		}

		// Même garde RG-10 que les autres créations, au cas où l'email
		// existerait déjà avec un autre rôle.
		if (utilisateurs.existeAvecEmailInsensibleACasse(emailAdmin)) {
			logger.warn("ADMIN_EMAIL ({}) correspond déjà à un compte d'un autre rôle : "
					+ "compte administrateur non créé", emailAdmin);
			return;
		}

		var admin = new Utilisateur(
				emailAdmin,
				encodeurMotsDePasse.encode(motDePasseAdmin),
				"Administrateur",
				"Système",
				RoleUtilisateur.ADMIN,
				true,
				// Mot de passe défini par l'opérateur : pas temporaire.
				false);
		utilisateurs.save(admin);

		logger.info("Compte administrateur créé pour {} (mot de passe défini via "
				+ "ADMIN_PASSWORD, non journalisé)", emailAdmin);
	}
}
