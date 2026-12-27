import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Spécialité renvoyée par l'API (miroir de SpecialiteResponse côté backend). */
export interface Specialite {
  id: number;
  nom: string;
}

/**
 * Gestion du catalogue de spécialités (A3, sprint S3). Toutes les requêtes
 * partent avec l'en-tête `Authorization` grâce à l'intercepteur JWT ; le
 * serveur exige le rôle ADMIN (RG-12) et applique RG-11 (unicité du nom,
 * suppression refusée si un médecin est rattaché).
 */
@Injectable({ providedIn: 'root' })
export class SpecialiteService {
  private readonly http = inject(HttpClient);

  /** Liste triée par ordre alphabétique (backend). */
  lister(): Observable<Specialite[]> {
    return this.http.get<Specialite[]>('/api/admin/specialites');
  }

  creer(nom: string): Observable<Specialite> {
    return this.http.post<Specialite>('/api/admin/specialites', { nom });
  }

  renommer(id: number, nom: string): Observable<Specialite> {
    return this.http.put<Specialite>(`/api/admin/specialites/${id}`, { nom });
  }

  supprimer(id: number): Observable<void> {
    return this.http.delete<void>(`/api/admin/specialites/${id}`);
  }
}
