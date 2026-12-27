package com.medirdv.security;

import com.medirdv.config.LockProperties;
import com.medirdv.dto.ErreurDto;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Verrou de première connexion (RG-19, ADR 0004) : tant que le mot de passe
 * temporaire n'a pas été changé, le compte ne peut faire **aucune** action —
 * la réponse est 423 Locked avec la référence de la règle, et le client est
 * alors renvoyé vers l'écran de changement de mot de passe.
 *
 * Le verrou se lit dans le jeton ({@code motDePasseTemporaire}, claim posée à
 * l'émission) : aucune requête supplémentaire en base, et un jeton émis avant
 * ce sprint (sans la claim) n'est pas bloqué — il ne portait aucun verrou à
 * l'époque. La liste des routes toujours ouvertes vient de la même
 * configuration que la chaîne de sécurité ({@link LockProperties}).
 *
 * Le filtre tourne juste après {@link JwtAuthenticationFilter} : le principal
 * est déjà posé, on ne fait que le relire.
 */
public class VerrouPremiereConnexionFilter extends OncePerRequestFilter {

	private static final Logger logger = LoggerFactory.getLogger(VerrouPremiereConnexionFilter.class);

	private static final String MESSAGE_VERROU =
			"Vous devez changer votre mot de passe avant toute autre action";

	private final LockProperties verrou;
	private final ObjectMapper objectMapper;

	public VerrouPremiereConnexionFilter(LockProperties verrou, ObjectMapper objectMapper) {
		this.verrou = verrou;
		this.objectMapper = objectMapper;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse,
			FilterChain chaine) throws ServletException, IOException {

		Authentication authentification = SecurityContextHolder.getContext().getAuthentication();
		boolean verrouille = authentification != null
				&& authentification.getPrincipal() instanceof UtilisateurConnecte connecte
				&& connecte.motDePasseTemporaire()
				&& !verrou.estHorsVerrou(requete);

		if (!verrouille) {
			chaine.doFilter(requete, reponse);
			return;
		}

		logger.debug("Verrou RG-19 : {} refusée (mot de passe temporaire non changé)",
				requete.getRequestURI());
		reponse.setStatus(HttpStatus.LOCKED.value());
		reponse.setContentType(MediaType.APPLICATION_JSON_VALUE);
		reponse.setCharacterEncoding("UTF-8");
		objectMapper.writeValue(reponse.getWriter(),
				ErreurDto.avecRegle(MESSAGE_VERROU, "RG-19"));
	}
}
