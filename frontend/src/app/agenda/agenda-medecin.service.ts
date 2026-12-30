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
}
