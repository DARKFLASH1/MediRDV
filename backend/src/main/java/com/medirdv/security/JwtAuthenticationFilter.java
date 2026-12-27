package com.medirdv.security;

import com.medirdv.entity.RoleUtilisateur;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtre JWT (ADR 0002) : lit l'en-tête {@code Authorization: Bearer …},
 * vérifie le jeton et, s'il est valide, pose l'authentification dans le
 * {@code SecurityContext} — Spring Security applique ensuite les règles de rôle
 * de {@code SecurityConfig} sur chaque requête.
 *
 * Un jeton absent, expiré ou falsifié ne lève pas d'erreur : la requête continue
 * sans authentification et le garde-fou d'autorisation répond 401/403 si la
 * route le demande.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

	private static final String PREFIXE_BEARER = "Bearer ";

	private final JwtService jwtService;

	public JwtAuthenticationFilter(JwtService jwtService) {
		this.jwtService = jwtService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {

		String enTete = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (enTete != null && enTete.startsWith(PREFIXE_BEARER)
				&& SecurityContextHolder.getContext().getAuthentication() == null) {

			String jeton = enTete.substring(PREFIXE_BEARER.length());
			try {
				poserAuthentification(jeton, request);
			} catch (JwtException | IllegalArgumentException e) {
				// Invalide, expiré ou falsifié : on continue sans authentification.
				logger.debug("JWT rejeté : {}", e.getMessage());
			}
		}

		filterChain.doFilter(request, response);
	}

	private void poserAuthentification(String jeton, HttpServletRequest request) {
		Claims claims = jwtService.lire(jeton);
		RoleUtilisateur role = RoleUtilisateur.valueOf(claims.get("role", String.class));

		var principal = new UtilisateurConnecte(
				Long.valueOf(claims.getSubject()),
				claims.get("email", String.class),
				role,
				// Verrou RG-19 : claim absente sur un jeton ancien = pas de
				// verrou à l'époque, on ne bloque donc pas.
				Boolean.TRUE.equals(claims.get("motDePasseTemporaire", Boolean.class)));
		var autorites = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
		var authentification = new UsernamePasswordAuthenticationToken(principal, null, autorites);
		authentification.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

		SecurityContextHolder.getContext().setAuthentication(authentification);
	}
}
