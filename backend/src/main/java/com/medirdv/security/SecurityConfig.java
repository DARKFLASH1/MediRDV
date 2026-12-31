package com.medirdv.security;

import com.medirdv.config.LockProperties;
import com.medirdv.dto.ErreurDto;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.ObjectMapper;

/**
 * Chaîne de sécurité (ADR 0002) : API stateless, JWT dans un en-tête, rôles
 * vérifiés côté serveur (RG-12) et en-tête de protection XSS (ADR 0003).
 * La liste des routes publiques vient de {@link LockProperties} : c'est la
 * même que celle du verrou de première connexion (RG-19, ADR 0004).
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, LockProperties.class})
public class SecurityConfig {

	/**
	 * Hash des mots de passe : BCrypt, coût par défaut. Le mot de passe en
	 * clair ne franchit jamais cette frontière (RG-20, exigence transverse).
	 */
	@Bean
	public PasswordEncoder encodeurMotsDePasse() {
		return new BCryptPasswordEncoder();
	}

	/**
	 * Politique CSP : seuls les scripts de l'origine sont exécutables — un
	 * {@code <script>} injecté par une faille XSS est refusé par le navigateur.
	 * Les styles inline restent tolérés ({@code 'unsafe-inline'}) car Angular
	 * Material injecte son thème dans la page.
	 */
	private static final String POLITIQUE_CSP = "default-src 'self'; "
			+ "script-src 'self'; "
			+ "style-src 'self' 'unsafe-inline'; "
			+ "img-src 'self' data:; "
			+ "object-src 'none'; "
			+ "base-uri 'self'; "
			+ "frame-ancestors 'none'";

	@Bean
	SecurityFilterChain chaineFiltrage(HttpSecurity http, JwtAuthenticationFilter filtreJwt,
			VerrouPremiereConnexionFilter verrou, LockProperties proprietesVerrou,
			ObjectMapper objectMapper) throws Exception {

		http
				// Pas de cookie de session : l'identité vient uniquement du JWT,
				// donc pas de protection CSRF à maintenir (aucun état à voler
				// via un formulaire tiers).
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(gestion -> gestion
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(autorisations -> {
						autorisations
								// Public : la liste hors verrou (RG-19) —
								// inscription/connexion, santé, Swagger. C'est
								// la même source que le verrou, exprimée une
								// seule fois (LockProperties).
								.requestMatchers(proprietesVerrou.horsVerrou()
										.toArray(String[]::new))
								.permitAll()
								// Réservé à l'administrateur (RG-12, issue A2).
								.requestMatchers("/api/admin/**").hasRole("ADMIN")
								// Réservé au médecin connecté (RG-12, issue M1) :
								// le service ne manipule que SES plages, l'identifiant
								// venant du jeton.
								.requestMatchers("/api/medecin/**").hasRole("MEDECIN")
								// Réservé au secrétariat (RG-12, issue SE1) : le
								// tableau du jour couvre tous les médecins, mais
								// reste interdit aux autres rôles.
								.requestMatchers("/api/secretariat/**").hasRole("SECRETAIRE")
								// Rendez-vous réservés au patient (P4, RG-12) : le
								// patient ne manipule que SES rendez-vous, son
								// identifiant venant du jeton.
								.requestMatchers("/api/rendez-vous/**").hasRole("PATIENT")
								// Tout le reste exige un jeton valide : défaut sûr,
								// un nouvel endpoint oublié n'est pas public par hasard.
								.anyRequest().authenticated();
					})
				.headers(entetes -> entetes
						.contentSecurityPolicy(csp -> csp.policyDirectives(POLITIQUE_CSP)))
				.exceptionHandling(gestions -> gestions
						.authenticationEntryPoint((requete, reponse, e) ->
								repondreJson(reponse, HttpStatus.UNAUTHORIZED,
										"Authentification requise : envoyez un jeton dans l'en-tête Authorization",
										objectMapper))
						.accessDeniedHandler((requete, reponse, e) ->
								repondreJson(reponse, HttpStatus.FORBIDDEN,
										"Accès refusé : votre rôle ne permet pas cette action",
									 objectMapper)))
				.addFilterBefore(filtreJwt, UsernamePasswordAuthenticationFilter.class)
				// Verrou RG-19 : après le filtre JWT, le principal est posé.
				.addFilterAfter(verrou, JwtAuthenticationFilter.class);

		return http.build();
	}

	/**
	 * Verrou de première connexion (RG-19, ADR 0004) : 423 sur toute action
	 * tant que le mot de passe temporaire n'a pas été changé. Bean ici plutôt
	 * que {@code @Component} : il dépend de la même configuration que la chaîne
	 * et suit donc exactement ses règles.
	 */
	@Bean
	VerrouPremiereConnexionFilter verrouPremiereConnexion(LockProperties proprietesVerrou,
			ObjectMapper objectMapper) {
		return new VerrouPremiereConnexionFilter(proprietesVerrou, objectMapper);
	}

	private static void repondreJson(HttpServletResponse reponse, HttpStatus statut,
			String message, ObjectMapper objectMapper) throws IOException {
		reponse.setStatus(statut.value());
		reponse.setContentType(MediaType.APPLICATION_JSON_VALUE);
		reponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
		objectMapper.writeValue(reponse.getWriter(), ErreurDto.simple(message));
	}
}
