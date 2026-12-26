import { Routes } from '@angular/router';
import { HealthPage } from './health/health.page';

export const routes: Routes = [
  // Le squelette fonctionnel n'a qu'une page : l'état du système (S1).
  { path: '', component: HealthPage },
];
