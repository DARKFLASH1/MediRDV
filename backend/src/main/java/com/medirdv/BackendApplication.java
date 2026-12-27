package com.medirdv;

import com.medirdv.config.CliniqueProperties;
import com.medirdv.config.ReservationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
// Propriétés de configuration partagées (clinique, réservation) : enregistrées
// ici plutôt que sur une classe de service, pour rester indépendantes de la
// couche qui les utilise.
@EnableConfigurationProperties({CliniqueProperties.class, ReservationProperties.class})
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}
