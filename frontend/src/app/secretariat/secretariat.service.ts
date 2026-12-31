import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { StatutRendezVous } from '../rendezvous/statut-rendez-vous';

/** Tableau du jour du secrétariat — miroir de TableauJourResponse (SE1). */
export interface TableauJour {
  /** Fuseau IANA de la clinique pour l'affichage en heure locale (RG-13). */
  fuseau: string;
  /** Date locale du tableau, AAAA-MM-JJ. */
  date: string;
  /** Rendez-vous de la journée, tous médecins et tous statuts, triés par heure. */
  rendezVous: RendezVous[];
}

/**
 * Tableau du jour de la clinique (SE1, sprint S5) : les rendez-vous de tous
 * les médecins, tels que les voit le secrétaire (RG-12). Les paramètres sont
 * optionnels — sans eux, le serveur renvoie aujourd'hui, tous les médecins et
 * tous les statuts (RG-13).
 */
@Injectable({ providedIn: 'root' })
export class SecretariatService {
  private readonly http = inject(HttpClient);

  charger(
    date?: string | null,
    medecinId?: number | null,
    statut?: StatutRendezVous | null,
  ): Observable<TableauJour> {
    let params = new HttpParams();
    if (date) {
      params = params.set('date', date);
    }
    if (medecinId) {
      params = params.set('medecinId', medecinId);
    }
    if (statut) {
      params = params.set('statut', statut);
    }
    return this.http.get<TableauJour>('/api/secretariat/rendez-vous', { params });
  }
}
