import { Routes } from '@angular/router';
import { AdminPage } from './admin/admin.page';
import { AgendaMedecinPage } from './agenda/agenda-medecin.page';
import { gardeConnexion } from './auth/auth.guard';
import { ConnexionPage } from './connexion/connexion.page';
import { DisponibilitesPage } from './disponibilites/disponibilites.page';
import { HealthPage } from './health/health.page';
import { InscriptionPage } from './inscription/inscription.page';
import { LayoutPersonnel } from './layout-personnel/layout-personnel';
import { MedecinProfilPage } from './medecins/medecin-profil.page';
import { MedecinsPage } from './medecins/medecins.page';
import { MotDePassePage } from './mot-de-passe/mot-de-passe.page';
import { MesRendezVousPage } from './rendezvous/mes-rendez-vous.page';
import { ReservationPatientPage } from './secretariat/reservation-patient.page';
import { TableauJourPage } from './secretariat/tableau-jour.page';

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

  // Espace médecin (S5) : layout du personnel partagé, agenda (M2/M3).
  {
    path: 'medecin',
    component: LayoutPersonnel,
    canActivate: [gardeConnexion],
    data: { roles: ['MEDECIN'] },
    children: [
      { path: '', redirectTo: 'agenda', pathMatch: 'full' },
      { path: 'agenda', component: AgendaMedecinPage },
    ],
  },

  // Espace secrétaire (S5) : layout du personnel partagé, tableau du jour
  // (SE1) et réservation pour un patient (SE5) — le serveur exige le rôle
  // SECRETAIRE sur /api/secretariat/**.
  {
    path: 'secretariat',
    component: LayoutPersonnel,
    canActivate: [gardeConnexion],
    data: { roles: ['SECRETAIRE'] },
    children: [
      { path: '', redirectTo: 'jour', pathMatch: 'full' },
      { path: 'jour', component: TableauJourPage },
      { path: 'reservation', component: ReservationPatientPage },
    ],
  },

  // Mes disponibilités (M1) : réservé au médecin (RG-12) — le serveur ne
  // manipule que les plages du jeton.
  {
    path: 'disponibilites',
    component: DisponibilitesPage,
    canActivate: [gardeConnexion],
    data: { roles: ['MEDECIN'] },
  },

  // Trouver un médecin et voir ses créneaux libres (P3) : réservé au patient
  // côté navigateur ; le serveur exige de toute façon une authentification
  // (RG-12) et ne renvoie aucune donnée de compte.
  {
    path: 'medecins',
    component: MedecinsPage,
    canActivate: [gardeConnexion],
    data: { roles: ['PATIENT'] },
  },
  {
    path: 'medecins/:id',
    component: MedecinProfilPage,
    canActivate: [gardeConnexion],
    data: { roles: ['PATIENT'] },
  },

  // Mes rendez-vous (P7) : le patient ne voit que ses propres rendez-vous
  // (RG-12) — le serveur filtre par l'identité du jeton.
  {
    path: 'mes-rendez-vous',
    component: MesRendezVousPage,
    canActivate: [gardeConnexion],
    data: { roles: ['PATIENT'] },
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
