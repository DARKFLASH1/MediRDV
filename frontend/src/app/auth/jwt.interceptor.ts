import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Intercepteur JWT (ADR 0002 et ADR 0003) : ajoute l'en-tête
 * `Authorization: Bearer …` à chaque requête de l'application.
 *
 * Deux réponses du serveur changent de trajectoire :
 * - **401** hors authentification (jeton expiré ou falsifié) : déconnexion
 *   automatique, l'utilisateur n'est pas laissé sur une page qui échouerait
 *   en silence ;
 * - **423** (verrou RG-19) : le mot de passe temporaire n'a pas été changé,
 *   toutes les actions sont refusées — on ramène directement vers l'écran de
 *   changement de mot de passe.
 */
export const intercepteurJeton: HttpInterceptorFn = (requete, suivant) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const jeton = auth.token;

  let requeteModifiee = requete;
  if (jeton) {
    requeteModifiee = requete.clone({
      setHeaders: { Authorization: `Bearer ${jeton}` },
    });
  }

  return suivant(requeteModifiee).pipe(
    catchError((erreur) => {
      const statut = erreur instanceof HttpErrorResponse ? erreur.status : 0;
      const estAppelAuth = requete.url.includes('/api/auth/');

      if (statut === 401 && !estAppelAuth) {
        auth.deconnexion();
      }

      // RG-19 : on évite de reboucler si on est déjà sur la page concernée.
      if (statut === 423 && router.url !== '/mot-de-passe') {
        router.navigate(['/mot-de-passe']);
      }

      return throwError(() => erreur);
    }),
  );
};
