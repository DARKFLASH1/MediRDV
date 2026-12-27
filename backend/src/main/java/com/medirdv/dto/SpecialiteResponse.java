package com.medirdv.dto;

/**
 * Spécialité renvoyée par l'API (A3, sprint S3).
 *
 * @param id  Identifiant de la spécialité.
 * @param nom Nom saisi par l'administrateur.
 */
public record SpecialiteResponse(Long id, String nom) {
}
