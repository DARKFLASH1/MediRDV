import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { StatutRendezVous } from './statut-rendez-vous';

/** Demande de réservation d'un créneau (P4) — miroir de CreerRendezVousRequest. */
export interface CreerRendezVous {
  /** Identifiant du médecin choisi. */
  medecinId: number;
  /** Début du créneau, instant UTC ISO-8601 tel que renvoyé par le profil (RG-13). */
  debut: string;
  /** Motif de consultation, obligatoire, 255 caractères max (RG-14). */
  motif: string;
}

/** Demande de report d'un rendez-vous (P6) — miroir de ReporterRendezVousRequest. */
export interface ReporterRendezVous {
  /** Médecin du nouveau créneau (le même ou un autre). */
  medecinId: number;
  /** Début du nouveau créneau, instant UTC ISO-8601. */
  debut: string;
}

/** Mes rendez-vous séparés en deux sections — miroir de MesRendezVousResponse (P7). */
export interface MesRendezVous {
  /** Fuseau IANA de la clinique : à passer à Intl pour l'affichage (RG-13). */
  fuseau: string;
  /** Rendez-vous à venir, du plus proche au plus lointain. */
  aVenir: RendezVous[];
  /** Rendez-vous passés (terminés, annulés, absents ou écoulés). */
  passes: RendezVous[];
}

/** Rendez-vous renvoyé par l'API — miroir de RendezVousResponse (P4, P7). */
export interface RendezVous {
  id: number;
  medecinId: number;
  nomMedecin: string;
  prenomMedecin: string;
  specialite: string;
  patientId: number;
  nomPatient: string;
  prenomPatient: string;
  /** Téléphone du patient (visible par le personnel soignant). */
  telephonePatient?: string;
  /** Début et fin, instants UTC ISO-8601 (RG-13). */
  debut: string;
  fin: string;
  statut: StatutRendezVous;
  motif: string;
}

/**
 * Réservation, annulation et report des rendez-vous du patient (P4, P5, P6,
 * sprint S4). L'identité du patient vient du jeton JWT (intercepteur), jamais
 * du corps de la requête (RG-12). Le serveur valide le créneau (RG-15), le
 * motif (RG-14), les chevauchements (RG-01, RG-03), le délai d'annulation ou
 * de report (RG-02), les transitions de statut (RG-04) et l'atomicité du
 * report (RG-06).
 */
@Injectable({ providedIn: 'root' })
export class RendezVousService {
  private readonly http = inject(HttpClient);

  /** Réserve un créneau et renvoie le rendez-vous créé au statut RESERVE. */
  reserver(demande: CreerRendezVous): Observable<RendezVous> {
    return this.http.post<RendezVous>('/api/rendez-vous', demande);
  }

  /**
   * Liste les rendez-vous du patient connecté (P7), en deux sections à venir
   * et passés, avec le fuseau de la clinique (RG-13). Seuls les rendez-vous
   * du patient du jeton sont renvoyés (RG-12).
   */
  lister(): Observable<MesRendezVous> {
    return this.http.get<MesRendezVous>('/api/rendez-vous');
  }

  /**
   * Annule un rendez-vous du patient connecté (P5) : statut ANNULE, créneau
   * libéré. Refusé par le serveur à moins de 2 h du début (RG-02).
   */
  annuler(id: number): Observable<RendezVous> {
    return this.http.delete<RendezVous>(`/api/rendez-vous/${id}`);
  }

  /**
   * Reporte un rendez-vous sur un nouveau créneau (P6) : l'ancien est annulé
   * et le nouveau créé dans une seule transaction avec le même motif (RG-06).
   * Le résultat renvoyé est le nouveau rendez-vous, au statut RESERVE.
   */
  reporter(id: number, demande: ReporterRendezVous): Observable<RendezVous> {
    return this.http.post<RendezVous>(`/api/rendez-vous/${id}/report`, demande);
  }
}
