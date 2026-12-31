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

/** Fiche courte d'un patient retrouvé par la recherche (SE5). */
export interface PatientResume {
  id: number;
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
}

/** Demande de réservation pour un patient choisi (SE5). */
export interface ReserverPourPatient {
  patientId: number;
  medecinId: number;
  /** Début du créneau, instant UTC ISO-8601 (RG-13). */
  debut: string;
  motif: string;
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

  /**
   * Marque un patient comme arrivé (SE2, sprint S5) : le serveur passe le
   * rendez-vous RESERVE ou CONFIRME à ARRIVE (RG-04), uniquement le jour du
   * rendez-vous (RG-07), et historise le changement avec le secrétaire comme
   * auteur (RG-16). Refusé en 400 pour un autre statut ou un autre jour, en
   * 404 si le rendez-vous n'existe pas.
   */
  marquerArrive(id: number): Observable<RendezVous> {
    return this.http.post<RendezVous>(`/api/secretariat/rendez-vous/${id}/arrivee`, null);
  }

  /**
   * Marque un patient comme absent (SE3, sprint S5) : le serveur passe le
   * rendez-vous RESERVE ou CONFIRME à ABSENT (RG-04), uniquement le jour du
   * rendez-vous et après son heure de début (RG-07), et historise le
   * changement avec le secrétaire comme auteur (RG-16). Refusé en 400 pour un
   * autre statut, un autre jour ou une heure de début pas encore atteinte, en
   * 404 si le rendez-vous n'existe pas.
   */
  marquerAbsent(id: number): Observable<RendezVous> {
    return this.http.post<RendezVous>(`/api/secretariat/rendez-vous/${id}/absence`, null);
  }

  /**
   * Change le statut d'un rendez-vous (SE4, sprint S5) : CONFIRME depuis
   * RESERVE, TERMINE depuis ARRIVE ou ANNULE depuis RESERVE/CONFIRME (RG-04).
   * La secrétaire n'est pas soumise au délai de 2 h pour annuler (RG-02) et
   * le changement est historisé avec elle comme auteur (RG-16). Refusé en 400
   * pour une transition interdite ou un statut invalide, en 404 si le
   * rendez-vous n'existe pas.
   */
  changerStatut(id: number, statut: 'CONFIRME' | 'TERMINE' | 'ANNULE'): Observable<RendezVous> {
    return this.http.post<RendezVous>(`/api/secretariat/rendez-vous/${id}/statut`, { statut });
  }

  /**
   * Recherche un patient par nom, prénom ou email (SE5, sprint S5) : la
   * secrétaire retrouve l'appelant avant de réserver pour lui. Un patient
   * sans compte n'est pas en base et n'apparaît pas. Refusé en 400 si le
   * terme fait moins de 2 caractères (RG-12 : réponse sans donnée de compte).
   */
  rechercherPatients(recherche: string): Observable<PatientResume[]> {
    return this.http.get<PatientResume[]>('/api/secretariat/patients', {
      params: { recherche },
    });
  }

  /**
   * Réserve un créneau pour un patient choisi (SE5) : même validation que la
   * réservation par le patient (RG-14 motif, RG-15 créneau, RG-01 / RG-03
   * chevauchements, RG-18 médecin actif), historisé avec le secrétaire comme
   * auteur (RG-16). Refusé en 404 patient ou médecin introuvable, en 409
   * pour un créneau pris.
   */
  reserverPourPatient(demande: ReserverPourPatient): Observable<RendezVous> {
    return this.http.post<RendezVous>('/api/secretariat/rendez-vous', demande);
  }
}
