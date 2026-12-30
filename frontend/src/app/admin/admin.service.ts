import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Formulaire de création d'un compte secrétaire (A2). */
export interface DemandeSecretaire {
  nom: string;
  prenom: string;
  email: string;
}

/** Formulaire de création d'un compte médecin (A1) : spécialité + durée. */
export interface DemandeMedecin {
  nom: string;
  prenom: string;
  email: string;
  specialiteId: number;
  /** null = 30 minutes par défaut côté serveur (décision 6.1-3). */
  dureeConsultationMinutes: number | null;
}

/** Fiche d'un médecin affichée dans l'espace admin (A1). */
export interface Medecin {
  id: number;
  email: string;
  nom: string;
  prenom: string;
  specialite: string;
  dureeConsultationMinutes: number;
  /** false = compte désactivé (RG-17), toujours listé pour pouvoir le réactiver. */
  actif: boolean;
}

/** Compte de la clinique dans l'espace admin (A4) : tous rôles, désactivés compris. */
export interface CompteAdmin {
  id: number;
  email: string;
  nom: string;
  prenom: string;
  role: string;
  /** false = désactivé : ne peut plus se connecter (RG-17). */
  actif: boolean;
}

/**
 * Réponse de `POST /api/admin/secretaires` et `POST /api/admin/medecins` : le
 * mot de passe temporaire n'est renvoyé qu'une seule fois (RG-19) — le client
 * l'affiche et ne le conserve jamais (ni localStorage, ni historique).
 */
export interface CompteCree {
  id: number;
  email: string;
  nom: string;
  prenom: string;
  role: string;
  motDePasseTemporaire: string;
}

/**
 * Appels d'administration des comptes. Toute requête part avec l'en-tête
 * `Authorization` grâce à l'intercepteur JWT ; le serveur vérifie le rôle
 * ADMIN à chaque appel (RG-12) — masquer un bouton côté navigateur ne suffit
 * pas, mais évite les clics inutiles.
 */
@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);

  creerSecretaire(demande: DemandeSecretaire): Observable<CompteCree> {
    return this.http.post<CompteCree>('/api/admin/secretaires', demande);
  }

  creerMedecin(demande: DemandeMedecin): Observable<CompteCree> {
    return this.http.post<CompteCree>('/api/admin/medecins', demande);
  }

  listerMedecins(): Observable<Medecin[]> {
    return this.http.get<Medecin[]>('/api/admin/medecins');
  }

  /** Tous les comptes, désactivés compris (A4, RG-17). */
  listerComptes(): Observable<CompteAdmin[]> {
    return this.http.get<CompteAdmin[]>('/api/admin/comptes');
  }

  /** Désactive (actif=false) ou réactive (actif=true) un compte (A4, RG-17). */
  changerActivation(id: number, actif: boolean): Observable<CompteAdmin> {
    return this.http.patch<CompteAdmin>(`/api/admin/comptes/${id}`, { actif });
  }
}
