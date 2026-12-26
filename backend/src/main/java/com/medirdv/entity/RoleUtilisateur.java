package com.medirdv.entity;

/**
 * Les quatre rôles de MediRDV (RG-12). Stocké en texte lisible dans la colonne
 * {@code utilisateur.role} ({@code @Enumerated(EnumType.STRING)}), avec un
 * {@code CHECK} en base : ajouter un rôle demande une migration qui étend la
 * contrainte, pas un type ENUM rigide (voir docs/modele-donnees.md §4).
 */
public enum RoleUtilisateur {

	ADMIN,
	MEDECIN,
	SECRETAIRE,
	PATIENT
}
