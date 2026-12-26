import { Routes } from '@angular/router';
import { AdminPage } from './admin/admin.page';
import { gardeConnexion } from './auth/auth.guard';
import { ConnexionPage } from './connexion/connexion.page';
import { HealthPage } from './health/health.page';
import { InscriptionPage } from './inscription/inscription.page';

export const routes: Routes = [
  // Pages publiques.
  { path: '', component: HealthPage },
  { path: 'connexion', component: ConnexionPage },
  { path: 'inscription', component: InscriptionPage },

  // Route protégée : garde côté navigateur (confort) + rôle ADMIN exigé par
  // le serveur à chaque requête (RG-12, la vraie garantie).
  {
    path: 'admin',
    component: AdminPage,
    canActivate: [gardeConnexion],
    data: { roles: ['ADMIN'] },
  },

  // Inconnu → accueil (pas de page 404 pour l'instant).
  { path: '**', redirectTo: '' },
];
