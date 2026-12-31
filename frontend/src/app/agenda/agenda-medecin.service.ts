import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RendezVous } from '../rendezvous/rendez-vous.service';

/** Vue de l'agenda : un jour ou une semaine. */
export type VueAgenda = 'JOUR' | 'SEMAINE';

/** Agenda du médecin connecté — miroir de AgendaMedecinResponse (M2). */
export interface AgendaMedecin {
  /** Fuseau IANA de la clinique pour l'affichage en heure locale (RG-13). */
  fuseau: string;
  /** Premier jour affiché, date locale AAAA-MM-JJ. */
  dateDebut: string;
  /** Dernier jour affiché inclus. */
  dateFin: string;
  vue: VueAgenda;
  /** Rendez-vous actifs uniquement (RESERVE, CONFIRME, ARRIVE). */
  rendezVous: RendezVous[];
}

/**
 * Agenda du médecin (M2, sprint S5). L'identité du médecin vient du jeton
 * JWT : le client n'envoie jamais d'identifiant de médecin (RG-12).
 */
@Injectable({ providedIn: 'root' })
export class AgendaMedecinService {
  private readonly http = inject(HttpClient);

  charger(date?: string, vue?: VueAgenda): Observable<AgendaMedecin> {
    let params = new HttpParams();
    if (date) {
      params = params.set('date', date);
    }
    if (vue) {
      params = params.set('vue', vue);
    }
    return this.http.get<AgendaMedecin>('/api/medecin/agenda', { params });
  }

  /**
   * Clôture la consultation d'un rendez-vous ARRIVE (M3, sprint S5) :
   * le serveur passe le rendez-vous à TERMINE et historise le changement
   * (RG-04, RG-16). Refusé pour un autre statut (400, RG-04) ou le
   * rendez-vous d'un autre médecin (404, RG-12).
   */
  terminer(id: number): Observable<RendezVous> {
    return this.http.post<RendezVous>(`/api/medecin/rendez-vous/${id}/terminer`, null);
  }
}
