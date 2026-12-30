import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Filtres optionnels de la recherche de médecin (P2). */
export interface FiltresMedecins {
  /** Nom exact de la spécialité (liste déroulante). */
  specialite?: string;
  /** Partie du nom ou du prénom, sans tenir compte de la casse ni des accents. */
  nom?: string;
}

/** Fiche courte d'un médecin (P3) — miroir de MedecinResumeResponse. */
export interface MedecinResume {
  id: number;
  nom: string;
  prenom: string;
  specialite: string;
}

/** Créneau libre (P3) — instants UTC au format ISO-8601 (RG-13). */
export interface Creneau {
  debut: string;
  fin: string;
}

/** Créneaux d'un jour du fuseau de la clinique (RG-13). */
export interface JourCreneaux {
  /** Date locale `AAAA-MM-JJ` dans le fuseau de la clinique. */
  date: string;
  creneaux: Creneau[];
}

/** Profil d'un médecin et ses créneaux libres — miroir de CreneauxMedecinResponse. */
export interface CreneauxMedecin {
  medecinId: number;
  nom: string;
  prenom: string;
  specialite: string;
  dureeConsultationMinutes: number;
  /** Fuseau IANA de la clinique : à passer à Intl pour afficher les instants. */
  fuseau: string;
  /** Vide = « aucun créneau disponible » (P3). */
  jours: JourCreneaux[];
}

/**
 * Catalogue des médecins et de leurs créneaux libres (P3, sprint S3). Les
 * requêtes partent avec l'en-tête `Authorization` grâce à l'intercepteur JWT
 * (RG-12 : le serveur exige une authentification) ; le calcul est fait par le
 * serveur (RG-05) — ici on affiche les instants UTC en heure locale du
 * fuseau renvoyé par l'API (RG-13).
 */
@Injectable({ providedIn: 'root' })
export class MedecinService {
  private readonly http = inject(HttpClient);

  /**
   * Liste ou recherche des médecins actifs (P2, RG-17) — sans donnée de
   * compte. Les filtres vides ne sont pas envoyés : la requête est alors le
   * catalogue complet `/api/medecins`.
   */
  lister(filtres?: FiltresMedecins): Observable<MedecinResume[]> {
    let params = new HttpParams();
    if (filtres?.specialite) {
      params = params.set('specialite', filtres.specialite);
    }
    if (filtres?.nom) {
      params = params.set('nom', filtres.nom);
    }
    return this.http.get<MedecinResume[]>('/api/medecins', { params });
  }

  /** Profil + créneaux libres à venir, regroupés par jour local. */
  creneaux(id: number): Observable<CreneauxMedecin> {
    return this.http.get<CreneauxMedecin>(`/api/medecins/${id}/creneaux`);
  }
}
