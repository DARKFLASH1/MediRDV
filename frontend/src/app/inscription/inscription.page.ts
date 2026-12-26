import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AuthService, DemandeInscription } from '../auth/auth.service';

/** Longueur minimale du mot de passe (RG-20), en miroir du serveur. */
const LONGUEUR_MINIMALE_MOT_DE_PASSE = 8;

/**
 * Inscription d'un patient (P1, sprint S2). Le serveur reste seul juge des
 * règles (RG-10 email unique, RG-20 longueur) : le formulaire accélère
 * seulement la saisie en signalant les erreurs avant l'envoi.
 */
@Component({
  selector: 'app-inscription',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    RouterLink,
  ],
  styleUrl: './inscription.page.scss',
  templateUrl: './inscription.page.html',
})
export class InscriptionPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly formulaire = this.fb.nonNullable.group({
    nom: ['', [Validators.required, Validators.maxLength(100)]],
    prenom: ['', [Validators.required, Validators.maxLength(100)]],
    telephone: ['', [Validators.required, Validators.maxLength(20)]],
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', [Validators.required, Validators.minLength(LONGUEUR_MINIMALE_MOT_DE_PASSE)]],
  });

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  /** Message d'erreur du champ mot de passe, affiché dans <mat-error>. */
  erreurMotDePasse(): string | null {
    const champ = this.formulaire.controls.motDePasse;
    if (champ.hasError('required')) {
      return 'Le mot de passe est obligatoire';
    }
    if (champ.hasError('minlength')) {
      return 'Au moins 8 caractères (RG-20)';
    }
    return null;
  }

  sInscrire(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);

    const demande: DemandeInscription = this.formulaire.getRawValue();
    this.auth.inscription(demande).subscribe({
      next: () => {
        this.enCours.set(false);
        // Compte créé ET connecté : le jeton est déjà rangé par le service.
        this.router.navigate(['/']);
      },
      error: (reponse) => {
        this.enCours.set(false);
        // RG-10 (email déjà pris) et autres refus viennent du serveur, avec
        // la référence de la règle quand il y en a une.
        this.erreur.set(reponse?.error?.message ?? "L'inscription a échoué, réessayez.");
      },
    });
  }
}
