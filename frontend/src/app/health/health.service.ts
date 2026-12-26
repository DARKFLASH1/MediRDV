import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** État renvoyé par l'API (miroir du HealthDto côté backend). */
export interface HealthDto {
  /** « OK » si l'application et la base répondent, « KO » sinon. */
  statut: string;
  /** Détail de la base : « OK » ou « KO ». */
  base: string;
  /** Date et heure de la vérification, au format ISO 8601 (UTC). */
  horodatage: string;
}

/**
 * Appelle l'endpoint {@code GET /api/health} du backend.
 * En développement, la requête passe par le proxy configuré dans
 * `proxy.conf.json` (le navigateur ne parle pas à :8080 directement).
 */
@Injectable({ providedIn: 'root' })
export class HealthService {
  private readonly http = inject(HttpClient);

  verifier(): Observable<HealthDto> {
    return this.http.get<HealthDto>('/api/health');
  }
}
