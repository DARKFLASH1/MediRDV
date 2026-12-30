import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { AuthService } from '../auth/auth.service';
import { AdminService, CompteCree } from './admin.service';
import { ComptesAdminComponent } from './comptes-admin';
import { MedecinsAdminComponent } from './medecins-admin';
import { SpecialitesAdminComponent } from './specialites-admin';

/**
 * Espace administrateur (A2, sprint S2) : route protégée par `gardeConnexion`
 * avec le rôle ADMIN (RG-12) — et le serveur revérifie le rôle à chaque appel.
 *
 * Le mot de passe temporaire affiché après création (RG-19) n'est conservé que
 * dans un signal d'affichage : jamais dans le localStorage, jamais réutilisé.
 */
@Component({
  selector: 'app-admin',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    SpecialitesAdminComponent,
    MedecinsAdminComponent,
    ComptesAdminComponent,
  ],
  styleUrl: './admin.page.scss',
  templateUrl: './admin.page.html',
})
export class AdminPage {
  readonly auth = inject(AuthService);

  private readonly fb = inject(FormBuilder);
  private readonly admin = inject(AdminService);

  readonly formulaire = this.fb.nonNullable.group({
    nom: ['', [Validators.required, Validators.maxLength(100)]],
    prenom: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
  });

  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  /** Compte créé : le mot de passe temporaire s'affiche une seule fois (RG-19). */
  readonly compteCree = signal<CompteCree | null>(null);

  creerSecretaire(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);
    this.compteCree.set(null);

    this.admin.creerSecretaire(this.formulaire.getRawValue()).subscribe({
      next: (compte) => {
        this.enCours.set(false);
        this.compteCree.set(compte);
        // Le formulaire est vidé : rien ne rappelle le mot de passe si on
        // quitte la page, c'est voulu (affiché une seule fois).
        this.formulaire.reset();
      },
      error: (reponse) => {
        this.enCours.set(false);
        // RG-10 (email déjà utilisé) et autres refus viennent du serveur,
        // avec la référence de la règle quand il y en a une.
        this.erreur.set(reponse?.error?.message ?? 'La création a échoué, réessayez.');
      },
    });
  }

  fermerApercu(): void {
    this.compteCree.set(null);
  }
}
