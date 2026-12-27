import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { Specialite, SpecialiteService } from '../specialite/specialite.service';

/**
 * Gestion du catalogue de spécialités (A3, sprint S3), affichée dans
 * l'espace admin. RG-11 s'applique côté serveur (unicité du nom, suppression
 * refusée si un médecin est rattaché) : ici on affiche le refus tel qu'il
 * vient de l'API, avec sa référence de règle.
 */
@Component({
  selector: 'app-specialites-admin',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatListModule,
  ],
  styleUrl: './specialites-admin.scss',
  templateUrl: './specialites-admin.html',
})
export class SpecialitesAdminComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly specialites = inject(SpecialiteService);

  readonly liste = signal<Specialite[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  /** Spécialité en cours de renommage (null = aucune). */
  readonly enEdition = signal<number | null>(null);

  readonly formulaire = this.fb.nonNullable.group({
    nom: ['', [Validators.required, Validators.maxLength(100)]],
  });

  readonly formulaireRenommage = this.fb.nonNullable.group({
    nom: ['', [Validators.required, Validators.maxLength(100)]],
  });

  ngOnInit(): void {
    this.recharger();
  }

  recharger(): void {
    this.specialites.lister().subscribe({
      next: (liste) => this.liste.set(liste),
      error: () => this.erreur.set('Impossible de charger les spécialités.'),
    });
  }

  creer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);

    this.specialites.creer(this.formulaire.getRawValue().nom.trim()).subscribe({
      next: () => {
        this.enCours.set(false);
        this.formulaire.reset();
        this.recharger();
      },
      error: (reponse) => {
        this.enCours.set(false);
        // RG-11 (nom déjà utilisé) vient du serveur, avec la règle.
        this.erreur.set(reponse?.error?.message ?? 'La création a échoué, réessayez.');
      },
    });
  }

  commencerRenommage(specialite: Specialite): void {
    this.erreur.set(null);
    this.enEdition.set(specialite.id);
    this.formulaireRenommage.setValue({ nom: specialite.nom });
  }

  annulerRenommage(): void {
    this.enEdition.set(null);
  }

  renommer(specialite: Specialite): void {
    if (this.formulaireRenommage.invalid) {
      this.formulaireRenommage.markAllAsTouched();
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);

    this.specialites
      .renommer(specialite.id, this.formulaireRenommage.getRawValue().nom.trim())
      .subscribe({
        next: () => {
          this.enCours.set(false);
          this.enEdition.set(null);
          this.recharger();
        },
        error: (reponse) => {
          this.enCours.set(false);
          this.erreur.set(reponse?.error?.message ?? 'Le renommage a échoué, réessayez.');
        },
      });
  }

  supprimer(specialite: Specialite): void {
    // Pas de window.confirm : le serveur refuse lui-même si un médecin est
    // rattaché (RG-11), le refus s'affiche sous la liste.
    this.enCours.set(true);
    this.erreur.set(null);

    this.specialites.supprimer(specialite.id).subscribe({
      next: () => {
        this.enCours.set(false);
        this.recharger();
      },
      error: (reponse) => {
        this.enCours.set(false);
        this.erreur.set(reponse?.error?.message ?? 'La suppression a échoué, réessayez.');
      },
    });
  }
}
