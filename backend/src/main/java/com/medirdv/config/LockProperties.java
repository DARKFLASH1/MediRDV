package com.medirdv.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Routes toujours ouvertes, sans jeton (S2) et sans verrou de première
 * connexion (RG-19, sprint S3).
 *
 * La même liste sert deux fois, exprimée une seule fois : {@code SecurityConfig}
 * l'utilise pour {@code permitAll()} et le verrou l'utilise pour savoir ce
 * qu'il laisse passer. Une route retirée de cette liste devient donc à la fois
 * protégée par un jeton **et** soumise au verrou — pas de fenêtre où l'une des
 * deux règles l'aurait oubliée.
 */
@ConfigurationProperties(prefix = "medirdv.verrou")
public record LockProperties(List<String> horsVerrou) {

	/** La requête vise-t-elle une route de la liste ? */
	public boolean estHorsVerrou(HttpServletRequest requete) {
		return horsVerrou.stream()
				.map(PathPatternRequestMatcher::pathPattern)
				.anyMatch(matcher -> matcher.matches(requete));
	}
}
