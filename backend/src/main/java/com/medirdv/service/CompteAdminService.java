package com.medirdv.service;

import com.medirdv.config.ReservationProperties;
import com.medirdv.dto.CompteAdminResponse;
import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerSecretaireRequest;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.exception.RessourceIntrouvable;
import com.medirdv.repository.UtilisateurRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Création de comptes secrétaires par un administrateur (A2, sprint S2) et
 * activation/désactivation des comptes (A4, sprint S3). Les comptes médecins
 * (A1) sont portés par {@link MedecinService} : mêmes règles, même
 * générateur de mot de passe temporaire.
 *
 * Règles couvertes :
 * - RG-10 : email unique quelle que soit la casse, refusé avant toute écriture
 *   (l'index {@code ux_utilisateur_email} tranche en cas de double soumission) ;
 * - RG-19 : le compte reçoit un mot de passe **temporaire** généré par le
 *   serveur, renvoyé une seule fois à l'administrateur, et marqué comme tel
 *   (`mot_de_passe_temporaire = TRUE`) pour imposer son changement à la
 *   première connexion — le verrou est appliqué par {@code SecurityConfig}
 *   (sprint S3, ADR 0004) ;
 * - RG-20 : le mot de passe généré fait au moins 8 caractères ;
 * - RG-17 (A4) : un compte n'est jamais supprimé mais **désactivé** — la
 *   personne ne peut plus se connecter (refus déjà en place dans
 *   {@link ConnexionService}) et ses données restent consultables ; la
 *   désactivation de son propre compte est refusée (sinon l'administrateur
 *   se verrouille dehors) ; celle d'un médecin ayant des rendez-vous actifs
 *   à venir est refusée avec le nombre concerné.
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
	private final RendezVousActifs rendezVousActifs;
	private final ReservationProperties reservation;
	private final Clock horloge;

	public CompteAdminService(UtilisateurRepository utilisateurs,
			PasswordEncoder encodeurMotsDePasse,
			GenerateurMotDePasseTemporaire generateurMotDePasse,
			RendezVousActifs rendezVousActifs, ReservationProperties reservation, Clock horloge) {
		this.utilisateurs = utilisateurs;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.generateurMotDePasse = generateurMotDePasse;
		this.rendezVousActifs = rendezVousActifs;
		this.reservation = reservation;
		this.horloge = horloge;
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

	/** Tous les comptes, désactivés compris (A4) — c'est la liste d'action de l'espace admin. */
	@Transactional(readOnly = true)
	public List<CompteAdminResponse> listerComptes() {
		return utilisateurs.listerTout().stream().map(CompteAdminResponse::depuis).toList();
	}

	/**
	 * Active ou désactive un compte (A4, RG-17). Opération idempotente :
	 * remettre un compte déjà dans l'état demandé ne change rien.
	 *
	 * @param compteId  Compte cible (identifiant de la ligne {@code utilisateur}).
	 * @param actif     {@code false} = désactiver.
	 * @param demandeur Identifiant du compte connecté (l'administrateur) :
	 *                  sert uniquement au refus de désactivation de son propre
	 *                  compte.
	 */
	@Transactional
	public CompteAdminResponse changerActivation(Long compteId, boolean actif, Long demandeur) {
		var compte = utilisateurs.findById(compteId)
				.orElseThrow(() -> new RessourceIntrouvable("Compte introuvable"));

		if (!actif) {
			// Refus de désactivation : jamais son propre compte, sinon le
			// dernier accès administrateur peut disparaître (critère A4).
			if (compteId.equals(demandeur)) {
				throw new ExceptionMetier("RG-17",
						"Vous ne pouvez pas désactiver votre propre compte");
			}

			// Un médecin ne peut être retiré que sans rendez-vous à venir
			// (RG-17) : l'historique des rendez-vous passés reste consultable,
			// mais on ne retire pas l'accès d'un agenda encore pris.
			if (compte.getRole() == RoleUtilisateur.MEDECIN) {
				// Fenêtre [maintenant, horizon[ : tout rendez-vous existant a
				// été créé au plus tard maintenant et borné à l'horizon
				// (ADR 0005), la fenêtre les couvre tous. L'implémentation S3
				// du port est vide (table rendez_vous en S4, issue #15) — le
				// refus lui-même est prouvé en unitaire (ADR 0005).
				Instant debut = Instant.now(horloge);
				Instant fin = debut.plus(reservation.horizonJours(), ChronoUnit.DAYS);
				int nombre = rendezVousActifs.parMedecin(compteId, debut, fin).size();
				if (nombre > 0) {
					throw new ExceptionMetier("RG-17", "Ce médecin a " + nombre
							+ " rendez-vous actifs à venir : désactivez-les d'abord");
				}
			}
		}

		compte.setActif(actif);
		utilisateurs.save(compte);

		logger.info("Compte {} : id={}, rôle={} ({})", actif ? "réactivé" : "désactivé",
				compte.getId(), compte.getRole(), compte.getEmail());

		return CompteAdminResponse.depuis(compte);
	}
}
