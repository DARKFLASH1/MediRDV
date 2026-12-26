package com.medirdv.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration du JWT, lue sous {@code medirdv.jwt.*} (voir application.yaml).
 * Le secret vient uniquement d'une variable d'environnement : aucune valeur par
 * défaut n'est codée en dur (règle « aucun secret dans le code »).
 *
 * @param secret        Clé HMAC-SHA256, au moins 32 caractères, fournie par
 *                      {@code JWT_SECRET} (voir .env.example).
 * @param dureeValidite Durée de vie d'un jeton, 30 minutes par défaut
 *                      ({@code JWT_DUREE_VALIDITE}) — compensation assumée de
 *                      l'ADR 0002 (pas de révocation immédiate).
 */
@ConfigurationProperties(prefix = "medirdv.jwt")
public record JwtProperties(String secret, Duration dureeValidite) {
}
