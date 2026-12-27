import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/**
 * Page de connexion (P1, sprint S2). Le message d'erreur vient toujours du
 * serveur : le client ne devine jamais si c'est l'email ou le mot de passe
 * qui est faux — c'est le serveur qui refuse sans le dire (RG-10, P1).
 */
@Component({
  selector: 'app-connexion',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    RouterLink,
  ],
  styleUrl: './connexion.page.scss',
  templateUrl: './connexion.page.html',
})
export class ConnexionPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly formulaire = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    motDePasse: ['', Validators.required],
  });

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);

  connecter(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);

    this.auth.connexion(this.formulaire.getRawValue()).subscribe({
      next: (reponse) => {
        this.enCours.set(false);
        // RG-19 : un compte créé par un administrateur doit changer son mot
        // de passe avant toute autre action — on y va directement.
        this.router.navigate([reponse.motDePasseTemporaire ? '/mot-de-passe' : '/']);
      },
      error: (reponse) => {
        this.enCours.set(false);
        // Le backend renvoie { message, code } : on affiche tel quel.
        this.erreur.set(reponse?.error?.message ?? 'Connexion impossible, réessayez.');
      },
    });
  }
}
