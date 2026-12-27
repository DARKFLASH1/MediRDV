package com.medirdv.service;

import com.medirdv.dto.CompteCreeResponse;
import com.medirdv.dto.CreerMedecinRequest;
import com.medirdv.dto.MedecinResponse;
import com.medirdv.entity.Medecin;
import com.medirdv.entity.RoleUtilisateur;
import com.medirdv.entity.Utilisateur;
import com.medirdv.exception.ExceptionMetier;
import com.medirdv.repository.MedecinRepository;
import com.medirdv.repository.SpecialiteRepository;
import com.medirdv.repository.UtilisateurRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comptes médecins (A1, sprint S3) : l'administrateur crée le compte et son
 * profil professionnel d'un seul geste, puis consulte la liste.
 *
 * Règles couvertes :
 * - RG-10 : email unique quelle que soit la casse, refusé avant toute écriture ;
 * - A1 : la spécialité doit exister dans le catalogue (A3) — un identifiant
 *   inconnu refuse la création ;
 * - A1 : durée de consultation fixe, 30 minutes par défaut (décision 6.1-3) ;
 * - RG-19 : le compte reçoit un mot de passe temporaire généré par le serveur,
 *   renvoyé une seule fois, et marqué comme tel pour imposer son changement à
 *   la première connexion — c'est le verrou de {@code SecurityConfig} (ADR
 *   0004) qui l'applique ;
 * - RG-20 : le mot de passe généré fait au moins 8 caractères.
 *
 * Le mot de passe en clair ne quitte ce service que dans la réponse : il n'est
 * ni journalisé, ni stocké (seul le hash BCrypt part en base).
 */
@Service
public class MedecinService {

	private static final Logger logger = LoggerFactory.getLogger(MedecinService.class);

	/** Durée par défaut d'une consultation (A1, décision 6.1-3). */
	private static final int DUREE_CONSULTATION_PAR_DEFAUT = 30;

	private final UtilisateurRepository utilisateurs;
	private final SpecialiteRepository specialites;
	private final MedecinRepository medecins;
	private final PasswordEncoder encodeurMotsDePasse;
	private final GenerateurMotDePasseTemporaire generateurMotDePasse;

	public MedecinService(UtilisateurRepository utilisateurs, SpecialiteRepository specialites,
			MedecinRepository medecins, PasswordEncoder encodeurMotsDePasse,
			GenerateurMotDePasseTemporaire generateurMotDePasse) {
		this.utilisateurs = utilisateurs;
		this.specialites = specialites;
		this.medecins = medecins;
		this.encodeurMotsDePasse = encodeurMotsDePasse;
		this.generateurMotDePasse = generateurMotDePasse;
	}

	/** Liste des médecins avec leur spécialité (espace admin). */
	@Transactional(readOnly = true)
	public List<MedecinResponse> lister() {
		return medecins.listerAvecCompte().stream().map(MedecinResponse::depuis).toList();
	}

	/** Crée le compte et le profil médecin d'un seul geste transactionnel. */
	@Transactional
	public CompteCreeResponse creer(CreerMedecinRequest demande) {
		// RG-10 : refus clair avant d'écrire, même si la base trancherait aussi.
		if (utilisateurs.existeAvecEmailInsensibleACasse(demande.email())) {
			throw new ExceptionMetier("RG-10", "Un compte existe déjà avec cet email");
		}

		// A1 : la spécialité fait partie du catalogue géré en A3.
		var specialite = specialites.findById(demande.specialiteId())
				.orElseThrow(() -> new ExceptionMetier(null,
						"Spécialité inconnue : choisissez-en une dans le catalogue"));

		String motDePasseTemporaire = generateurMotDePasse.generer();

		var compte = new Utilisateur(
				demande.email(),
				encodeurMotsDePasse.encode(motDePasseTemporaire),
				demande.nom(),
				demande.prenom(),
				RoleUtilisateur.MEDECIN,
				true,
				// RG-19 : à changer à la première connexion.
				true);
		utilisateurs.save(compte);

		int duree = demande.dureeConsultationMinutes() == null
				? DUREE_CONSULTATION_PAR_DEFAUT
				: demande.dureeConsultationMinutes();
		medecins.save(new Medecin(compte, specialite, duree));

		logger.info("Compte médecin créé : id={}, email={}, spécialité={} (durée {} min, mot de "
				+ "passe temporaire généré, non journalisé)", compte.getId(), compte.getEmail(),
				specialite.getNom(), duree);

		return new CompteCreeResponse(compte.getId(), compte.getEmail(), compte.getNom(),
				compte.getPrenom(), compte.getRole().name(), motDePasseTemporaire);
	}
}
