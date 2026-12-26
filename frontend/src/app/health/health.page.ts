import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { HealthDto, HealthService } from './health.service';

/**
 * Page d'accueil du squelette fonctionnel (S1) : affiche l'état renvoyé
 * par `GET /api/health`, donc la communication front → API → base.
 */
@Component({
  selector: 'app-health',
  imports: [MatCardModule, MatButtonModule],
  styleUrl: './health.page.scss',
  templateUrl: './health.page.html',
})
export class HealthPage implements OnInit {
  private readonly healthService = inject(HealthService);

  /** Dernier état reçu, ou null tant que la première réponse n'est pas arrivée. */
  readonly etat = signal<HealthDto | null>(null);
  readonly chargement = signal(false);
  readonly erreur = signal(false);

  ngOnInit(): void {
    this.recharger();
  }

  recharger(): void {
    this.chargement.set(true);
    this.erreur.set(false);
    this.healthService.verifier().subscribe({
      next: (etat) => {
        this.etat.set(etat);
        this.chargement.set(false);
      },
      error: () => {
        // Le backend est peut-être éteint : on affiche une erreur lisible
        // plutôt que de laisser la page vide.
        this.erreur.set(true);
        this.chargement.set(false);
      },
    });
  }
}
