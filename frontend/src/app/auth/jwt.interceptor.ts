import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Intercepteur JWT (ADR 0002 et ADR 0003) : ajoute l'en-tête
 * `Authorization: Bearer …` à chaque requête de l'application.
 *
 * Si le serveur répond 401 sur une hors-auth (jeton expiré ou falsifié),
 * l'utilisateur est automatiquement déconnecté et ramené à la page de
 * connexion — il ne reste pas bloqué sur une page qui échouerait en silence.
 */
export const intercepteurJeton: HttpInterceptorFn = (requete, suivant) => {
  const auth = inject(AuthService);
  const jeton = auth.token;

  let requeteModifiee = requete;
  if (jeton) {
    requeteModifiee = requete.clone({
      setHeaders: { Authorization: `Bearer ${jeton}` },
    });
  }

  return suivant(requeteModifiee).pipe(
    catchError((erreur) => {
      const est401 = erreur instanceof HttpErrorResponse && erreur.status === 401;
      const estAppelAuth = requete.url.includes('/api/auth/');
      if (est401 && !estAppelAuth) {
        auth.deconnexion();
      }
      return throwError(() => erreur);
    }),
  );
};
