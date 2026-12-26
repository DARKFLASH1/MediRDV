package com.medirdv.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Description OpenAPI de l'API MediRDV (exigence de la définition de
 * « terminé » : les endpoints sont documentés dans Swagger). Le schéma
 * {@code bearerAuth} permet d'essayer un endpoint protégé depuis Swagger UI
 * avec le jeton renvoyé par /api/auth/connexion.
 */
@Configuration
public class OpenApiConfig {

	private static final String SCHEME_BEARER = "bearerAuth";

	@Bean
	public OpenAPI apiMediRDV() {
		return new OpenAPI()
				.info(new Info()
						.title("API MediRDV")
						.description("Prise de rendez-vous de la clinique MediRDV. "
								+ "Les endpoints marqués nécessitent un jeton JWT "
								+ "obtenu via /api/auth/connexion.")
						.version("v1"))
				.addSecurityItem(new SecurityRequirement().addList(SCHEME_BEARER))
				.components(new Components()
						.addSecuritySchemes(SCHEME_BEARER, new SecurityScheme()
								.type(SecurityScheme.Type.HTTP)
								.scheme("bearer")
								.bearerFormat("JWT")));
	}
}
