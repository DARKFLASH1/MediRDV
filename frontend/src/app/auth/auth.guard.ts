import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/**
 * Garde de routes (S2) : redirige vers /connexion si personne n'est connecté,
 * et vers la page d'accueil si le rôle de la route ne correspond pas.
 *
 * Masquer une route côté Angular est du confort d'usage : le serveur, lui,
 * refuse aussi (RG-12) — les tests d'intégration le vérifient.
 *
 * Usage : `{ path: 'admin', component: AdminPage, canActivate: [gardeConnexion],
 *           data: { roles: ['ADMIN'] } }`
 */
export const gardeConnexion: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.estConnecte()) {
    return router.createUrlTree(['/connexion']);
  }

  const rolesAttendus = route.data?.['roles'] as string[] | undefined;
  if (rolesAttendus && !rolesAttendus.some((role) => auth.aLeRole(role))) {
    return router.createUrlTree(['/']);
  }

  return true;
};
