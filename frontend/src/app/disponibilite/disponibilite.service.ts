import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Plage hebdomadaire renvoyée par l'API (miroir de DisponibiliteResponse). */
export interface Disponibilite {
  id: number;
  /** 1 = lundi … 7 = dimanche (RG-13 : heure locale de la clinique). */
  jourSemaine: number;
  /** Heure au format `HH:mm`. */
  heureDebut: string;
  heureFin: string;
}

/** Formulaire d'une plage (M1) : les heures sont au format `HH:mm`. */
export interface DemandeDisponibilite {
  jourSemaine: number;
  heureDebut: string;
  heureFin: string;
}

/**
 * Disponibilités hebdomadaires du médecin (M1, sprint S3). Toutes les
 * requêtes partent avec l'en-tête `Authorization` grâce à l'intercepteur JWT ;
 * le serveur exige le rôle MEDECIN (RG-12) et ne manipule que les plages du
 * jeton — jamais celles d'un autre médecin. RG-08 est appliqué côté serveur
 * (ici on affiche son refus), RG-09 aussi : modifier ou supprimer une plage
 * ne touche jamais un rendez-vous déjà pris.
 */
@Injectable({ providedIn: 'root' })
export class DisponibiliteService {
  private readonly http = inject(HttpClient);

  /** Liste triée par jour puis heure (backend). */
  lister(): Observable<Disponibilite[]> {
    return this.http.get<Disponibilite[]>('/api/medecin/disponibilites');
  }

  creer(demande: DemandeDisponibilite): Observable<Disponibilite> {
    return this.http.post<Disponibilite>('/api/medecin/disponibilites', demande);
  }

  modifier(id: number, demande: DemandeDisponibilite): Observable<Disponibilite> {
    return this.http.put<Disponibilite>(`/api/medecin/disponibilites/${id}`, demande);
  }

  /** RG-09 : seule la plage disparaît, aucun rendez-vous n'est touché. */
  supprimer(id: number): Observable<void> {
    return this.http.delete<void>(`/api/medecin/disponibilites/${id}`);
  }
}
