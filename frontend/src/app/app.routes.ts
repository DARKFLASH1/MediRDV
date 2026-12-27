import { Routes } from '@angular/router';
import { AdminPage } from './admin/admin.page';
import { gardeConnexion } from './auth/auth.guard';
import { ConnexionPage } from './connexion/connexion.page';
import { DisponibilitesPage } from './disponibilites/disponibilites.page';
import { HealthPage } from './health/health.page';
import { InscriptionPage } from './inscription/inscription.page';
import { MotDePassePage } from './mot-de-passe/mot-de-passe.page';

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

  // Mes disponibilités (M1) : réservé au médecin (RG-12) — le serveur ne
  // manipule que les plages du jeton.
  {
    path: 'disponibilites',
    component: DisponibilitesPage,
    canActivate: [gardeConnexion],
    data: { roles: ['MEDECIN'] },
  },

  // Changement de mot de passe (RG-19) : atteignable avec un compte verrouillé
  // — le serveur n'accepte que cette route pour lui (423 partout ailleurs).
  {
    path: 'mot-de-passe',
    component: MotDePassePage,
    canActivate: [gardeConnexion],
  },

  // Inconnu → accueil (pas de page 404 pour l'instant).
  { path: '**', redirectTo: '' },
];
