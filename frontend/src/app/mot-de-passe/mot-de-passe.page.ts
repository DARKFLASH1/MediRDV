import { Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/** Les deux saisies doivent concorder (erreur portée sur le groupe entier). */
function motsDePasseIdentiques(groupe: AbstractControl): ValidationErrors | null {
  const nouveau = groupe.get('nouveauMotDePasse')?.value as string;
  const confirmation = groupe.get('confirmation')?.value as string;
  return nouveau && confirmation && nouveau !== confirmation ? { different: true } : null;
}

/**
 * Changement de mot de passe (RG-19, sprint S3). C'est la seule page atteignable
 * avec un compte verrouillé : le serveur renvoie 423 partout ailleurs tant que
 * le mot de passe temporaire n'a pas été remplacé, et l'intercepteur ramène ici.
 *
 * Le serveur exige le mot de passe actuel (un jeton volé ne suffit pas à
 * prendre la main) et renvoie un **nouveau** jeton : AuthService le remplace,
 * l'ancien resterait marqué « temporaire ».
 */
@Component({
  selector: 'app-mot-de-passe',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
  ],
  styleUrl: './mot-de-passe.page.scss',
  templateUrl: './mot-de-passe.page.html',
})
export class MotDePassePage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly formulaire = this.fb.nonNullable.group(
    {
      motDePasseActuel: ['', Validators.required],
      nouveauMotDePasse: ['', [Validators.required, Validators.minLength(8)]],
      confirmation: ['', Validators.required],
    },
    { validators: [motsDePasseIdentiques] },
  );

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  changer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);

    const { motDePasseActuel, nouveauMotDePasse } = this.formulaire.getRawValue();
    this.auth.changerMotDePasse({ motDePasseActuel, nouveauMotDePasse }).subscribe({
      next: () => {
        this.enCours.set(false);
        // Le verrou est levé côté serveur : l'application redevient normale.
        this.router.navigate(['/']);
      },
      error: (reponse) => {
        this.enCours.set(false);
        // « mot de passe actuel incorrect » et RG-20 viennent du serveur.
        this.erreur.set(reponse?.error?.message ?? 'Le changement a échoué, réessayez.');
      },
    });
  }
}
