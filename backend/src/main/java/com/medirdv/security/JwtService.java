package com.medirdv.security;

import com.medirdv.entity.Utilisateur;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/**
 * Émission et lecture des jetons JWT (ADR 0002). Une seule clé symétrique
 * signe et vérifie (HS256) : elle ne quitte jamais le serveur.
 */
@Service
public class JwtService {

	/** Longueur minimale d'une clé HMAC-SHA256, imposée par la norme (RFC 7518). */
	private static final int LONGUEUR_MINIMALE_CLE = 32;

	private final SecretKey cle;
	private final long dureeValiditeSecondes;

	public JwtService(JwtProperties proprietes) {
		byte[] octets = proprietes.secret().getBytes(StandardCharsets.UTF_8);
		if (octets.length < LONGUEUR_MINIMALE_CLE) {
			throw new IllegalStateException(
					"JWT_SECRET doit contenir au moins " + LONGUEUR_MINIMALE_CLE + " caractères "
							+ "(clé HMAC-SHA256). Générez-en une avec : openssl rand -base64 48");
		}
		this.cle = Keys.hmacShaKeyFor(octets);
		this.dureeValiditeSecondes = proprietes.dureeValidite().getSeconds();
	}

	/**
	 * Émet un jeton pour l'utilisateur connecté. Le payload ne contient que
	 * l'identité (sub, email, role) — jamais de secret (ADR 0003).
	 */
	public String generer(Utilisateur utilisateur) {
		Instant maintenant = Instant.now();
		return Jwts.builder()
				.subject(String.valueOf(utilisateur.getId()))
				.claim("email", utilisateur.getEmail())
				.claim("role", utilisateur.getRole().name())
				.claim("nom", utilisateur.getNom())
				.claim("prenom", utilisateur.getPrenom())
				// Verrou de première connexion (RG-19) : la claim permet au
				// verrou de trancher sans relire la base à chaque requête.
				.claim("motDePasseTemporaire", utilisateur.isMotDePasseTemporaire())
				.issuedAt(Date.from(maintenant))
				.expiration(Date.from(maintenant.plusSeconds(dureeValiditeSecondes)))
				.signWith(cle)
				.compact();
	}

	/**
	 * Lit et valide un jeton : signature vérifiée puis expiration. Lève
	 * {@link JwtException} si le jeton est falsifié, malformé ou expiré —
	 * l'appelant ne doit alors poser aucune authentification.
	 */
	public Claims lire(String jeton) {
		return Jwts.parser()
				.verifyWith(cle)
				.build()
				.parseSignedClaims(jeton)
				.getPayload();
	}

	public long getDureeValiditeSecondes() {
		return dureeValiditeSecondes;
	}
}
