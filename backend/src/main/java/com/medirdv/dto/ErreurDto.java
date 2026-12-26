package com.medirdv.dto;

import java.util.List;

/**
 * Corps d'erreur uniforme de l'API : un message compréhensible pour l'utilisateur
 * et, quand une règle métier est enfreinte, la référence de cette règle
 * (exigence transverse : « les erreurs métier renvoient la référence de la règle
 * enfreinte, ex. RG-02 »).
 *
 * @param message Message destiné à l'utilisateur, en français.
 * @param code    Référence de la règle (« RG-10 »…) ou {@code null} si la règle
 *                n'est pas en cause (ex. identifiants invalides).
 * @param champs  Violations de validation champ par champ, ou {@code null}.
 */
public record ErreurDto(String message, String code, List<ChampInvalid> champs) {

	public record ChampInvalid(String champ, String message) {
	}

	public static ErreurDto avecRegle(String message, String code) {
		return new ErreurDto(message, code, null);
	}

	public static ErreurDto simple(String message) {
		return new ErreurDto(message, null, null);
	}
}
