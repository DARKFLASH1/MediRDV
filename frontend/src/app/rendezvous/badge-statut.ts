import { Component, computed, input } from '@angular/core';
import { classeStatut, libelleStatut, StatutRendezVous } from './statut-rendez-vous';

/** Badge de statut partagé par les écrans patient, médecin et secrétaire. */
@Component({
  selector: 'app-badge-statut',
  template: `<span class="badge" [class]="classe()">{{ libelle() }}</span>`,
  styles: `
    .badge {
      border-radius: 1rem;
      display: inline-block;
      font-size: 0.78rem;
      font-weight: 500;
      padding: 0.2rem 0.6rem;
      white-space: nowrap;
    }
    .statut-reserve {
      background: #e8f0fe;
      color: #1e5aa8;
    }
    .statut-confirme {
      background: #e6f4ea;
      color: #137333;
    }
    .statut-arrive {
      background: #fff3e0;
      color: #b06000;
    }
    .statut-termine {
      background: #eceff1;
      color: #455a64;
    }
    .statut-annule,
    .statut-absent {
      background: #fce8e6;
      color: #b00020;
    }
  `,
})
export class BadgeStatut {
  readonly statut = input.required<StatutRendezVous>();
  readonly libelle = computed(() => libelleStatut(this.statut()));
  readonly classe = computed(() => classeStatut(this.statut()));
}
