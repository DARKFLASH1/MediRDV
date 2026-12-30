import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatListModule } from '@angular/material/list';
import { AdminService, CompteAdmin } from './admin.service';

/**
 * Activation / désactivation des comptes (A4, sprint S3), affichée dans
 * l'espace administrateur. RG-17 : un compte n'est jamais supprimé, il est
 * désactivé (la personne ne peut plus se connecter, ses données restent) et
 * reste listé ici pour pouvoir être réactivé.
 *
 * Les refus (son propre compte, médecin avec des rendez-vous actifs à venir)
 * viennent du serveur : leur message est affiché tel quel, avec la règle.
 */
@Component({
  selector: 'app-comptes-admin',
  imports: [MatCardModule, MatButtonModule, MatListModule],
  styleUrl: './comptes-admin.scss',
  templateUrl: './comptes-admin.html',
})
export class ComptesAdminComponent implements OnInit {
  private readonly admin = inject(AdminService);

  readonly liste = signal<CompteAdmin[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.recharger();
  }

  recharger(): void {
    this.admin.listerComptes().subscribe({
      next: (comptes) => this.liste.set(comptes),
      error: () => this.erreur.set('Impossible de charger les comptes.'),
    });
  }

  changerActivation(compte: CompteAdmin): void {
    this.enCours.set(true);
    this.erreur.set(null);

    // Un compte actif est désactivé, un compte désactivé est réactivé.
    this.admin.changerActivation(compte.id, !compte.actif).subscribe({
      next: () => {
        this.enCours.set(false);
        this.recharger();
      },
      error: (reponse) => {
        this.enCours.set(false);
        // RG-17 : refus du propre compte ou médecin avec rendez-vous à venir.
        this.erreur.set(
          reponse?.error?.message ?? "Le changement d'activation a échoué, réessayez.",
        );
      },
    });
  }
}
