import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Demande de réservation d'un créneau (P4) — miroir de CreerRendezVousRequest. */
export interface CreerRendezVous {
  /** Identifiant du médecin choisi. */
  medecinId: number;
  /** Début du créneau, instant UTC ISO-8601 tel que renvoyé par le profil (RG-13). */
  debut: string;
  /** Motif de consultation, obligatoire, 255 caractères max (RG-14). */
  motif: string;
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
  /** Début et fin, instants UTC ISO-8601 (RG-13). */
  debut: string;
  fin: string;
  statut: 'RESERVE' | 'CONFIRME' | 'ARRIVE' | 'TERMINE' | 'ANNULE' | 'ABSENT';
  motif: string;
}

/**
 * Réservation et annulation des rendez-vous du patient (P4, P5, sprint S4).
 * L'identité du patient vient du jeton JWT (intercepteur), jamais du corps de
 * la requête (RG-12). Le serveur valide le créneau (RG-15), le motif (RG-14),
 * les chevauchements (RG-01, RG-03), le délai d'annulation (RG-02) et les
 * transitions de statut (RG-04).
 */
@Injectable({ providedIn: 'root' })
export class RendezVousService {
  private readonly http = inject(HttpClient);

  /** Réserve un créneau et renvoie le rendez-vous créé au statut RESERVE. */
  reserver(demande: CreerRendezVous): Observable<RendezVous> {
    return this.http.post<RendezVous>('/api/rendez-vous', demande);
  }

  /**
   * Annule un rendez-vous du patient connecté (P5) : statut ANNULE, créneau
   * libéré. Refusé par le serveur à moins de 2 h du début (RG-02).
   */
  annuler(id: number): Observable<RendezVous> {
    return this.http.delete<RendezVous>(`/api/rendez-vous/${id}`);
  }
}
