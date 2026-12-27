import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';

/** Réponse de /api/auth/inscription et /api/auth/connexion. */
export interface ReponseJeton {
  token: string;
  type: string;
  expireDansSecondes: number;
  role: string;
  nom: string;
  prenom: string;
  /**
   * RG-19 : {@code true} quand un administrateur vient de créer le compte —
   * le client affiche alors l'écran de changement de mot de passe, le serveur
   * refusant de toute façon tout le reste en 423.
   */
  motDePasseTemporaire: boolean;
}

/** Formulaire du changement de mot de passe (RG-19, RG-20). */
export interface DemandeChangementMotDePasse {
  motDePasseActuel: string;
  nouveauMotDePasse: string;
}

/** Identité décodée depuis le JWT, pour l'affichage et la navigation. */
export interface UtilisateurConnecte {
  email: string;
  role: string;
  nom: string;
  prenom: string;
}

export interface DemandeInscription {
  nom: string;
  prenom: string;
  telephone: string;
  email: string;
  motDePasse: string;
}

export interface DemandeConnexion {
  email: string;
  motDePasse: string;
}

/**
 * Gestion de l'authentification côté client (ADR 0003) : le JWT est le seul
 * état, rangé dans le localStorage et renvoyé par l'intercepteur dans
 * l'en-tête Authorization. Le rôle lu dans le JWT sert uniquement à l'affichage
 * et à la navigation : la vraie vérification reste côté serveur (RG-12).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private static readonly CLE_TOKEN = 'medirdv_token';

  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  /** Utilisateur courant, ou null. Signal : la barre d'outils réagit au changement. */
  readonly utilisateur = signal<UtilisateurConnecte | null>(AuthService.lireStockage());

  /** Jeton brut à envoyer dans l'en-tête Authorization, ou null. */
  get token(): string | null {
    return localStorage.getItem(AuthService.CLE_TOKEN);
  }

  inscription(demande: DemandeInscription): Observable<ReponseJeton> {
    return this.http
      .post<ReponseJeton>('/api/auth/inscription', demande)
      .pipe(tap((reponse) => this.stocker(reponse)));
  }

  connexion(demande: DemandeConnexion): Observable<ReponseJeton> {
    return this.http
      .post<ReponseJeton>('/api/auth/connexion', demande)
      .pipe(tap((reponse) => this.stocker(reponse)));
  }

  /**
   * Change le mot de passe du compte connecté (RG-19) et range le **nouveau**
   * jeton renvoyé par le serveur : un jeton reste immuable, l'ancien porterait
   * encore la claim « temporaire » et le compte resterait verrouillé.
   */
  changerMotDePasse(demande: DemandeChangementMotDePasse): Observable<ReponseJeton> {
    return this.http
      .put<ReponseJeton>('/api/auth/mot-de-passe', demande)
      .pipe(tap((reponse) => this.stocker(reponse)));
  }

  /** Efface le jeton local et ramène l'utilisateur à la page de connexion. */
  deconnexion(): void {
    localStorage.removeItem(AuthService.CLE_TOKEN);
    this.utilisateur.set(null);
    this.router.navigate(['/connexion']);
  }

  estConnecte(): boolean {
    return this.utilisateur() !== null;
  }

  /** Contrôle de navigation uniquement (le serveur re-vérifie : RG-12). */
  aLeRole(role: string): boolean {
    return this.utilisateur()?.role === role;
  }

  private stocker(reponse: ReponseJeton): void {
    localStorage.setItem(AuthService.CLE_TOKEN, reponse.token);
    this.utilisateur.set(AuthService.dechiffrer(reponse.token));
  }

  /**
   * Décode le payload (base64url) du JWT sans dépendance externe. Une chaîne
   * illisible est considérée comme un jeton invalide : on la jette.
   */
  private static dechiffrer(jeton: string): UtilisateurConnecte | null {
    try {
      const parties = jeton.split('.');
      const base64 = parties[1].replace(/-/g, '+').replace(/_/g, '/');
      const payload = JSON.parse(atob(base64)) as Record<string, string>;
      return {
        email: payload['email'] ?? '',
        role: payload['role'] ?? '',
        nom: payload['nom'] ?? '',
        prenom: payload['prenom'] ?? '',
      };
    } catch {
      return null;
    }
  }

  private static lireStockage(): UtilisateurConnecte | null {
    const jeton = localStorage.getItem(AuthService.CLE_TOKEN);
    if (!jeton) {
      return null;
    }
    const utilisateur = AuthService.dechiffrer(jeton);
    if (!utilisateur) {
      localStorage.removeItem(AuthService.CLE_TOKEN);
    }
    return utilisateur;
  }
}
