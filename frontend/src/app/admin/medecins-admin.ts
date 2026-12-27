import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatSelectModule } from '@angular/material/select';
import { Specialite, SpecialiteService } from '../specialite/specialite.service';
import { AdminService, CompteCree, Medecin } from './admin.service';

/**
 * Création des comptes médecins (A1, sprint S3), affichée dans l'espace
 * administrateur. Le serveur applique RG-10 (email unique), exige une
 * spécialité du catalogue (A3) et renvoie le mot de passe temporaire une
 * seule fois (RG-19) — l'affichage suit : rien n'est conservé.
 */
@Component({
  selector: 'app-medecins-admin',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatSelectModule,
    MatListModule,
  ],
  styleUrl: './medecins-admin.scss',
  templateUrl: './medecins-admin.html',
})
export class MedecinsAdminComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly admin = inject(AdminService);
  private readonly specialiteService = inject(SpecialiteService);

  readonly specialites = signal<Specialite[]>([]);
  readonly liste = signal<Medecin[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  /** Compte créé : le mot de passe temporaire s'affiche une seule fois (RG-19). */
  readonly compteCree = signal<CompteCree | null>(null);

  readonly formulaire = this.fb.nonNullable.group({
    nom: ['', [Validators.required, Validators.maxLength(100)]],
    prenom: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    // null = rien de sélectionné : la spécialité est obligatoire (A1).
    specialiteId: [null as number | null, Validators.required],
    // Vide = 30 minutes par défaut côté serveur (décision 6.1-3).
    dureeConsultationMinutes: [null as number | null],
  });

  ngOnInit(): void {
    this.chargerSpecialites();
    this.chargerMedecins();
  }

  private chargerSpecialites(): void {
    this.specialiteService.lister().subscribe({
      next: (specialites) => this.specialites.set(specialites),
      error: () => this.erreur.set('Impossible de charger les spécialités.'),
    });
  }

  private chargerMedecins(): void {
    this.admin.listerMedecins().subscribe({
      next: (medecins) => this.liste.set(medecins),
      error: () => this.erreur.set('Impossible de charger les médecins.'),
    });
  }

  creer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    const { nom, prenom, email, specialiteId, dureeConsultationMinutes } =
      this.formulaire.getRawValue();
    // Jamais null ici : Validators.required a bloqué la soumission avant.
    if (specialiteId === null) {
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);
    this.compteCree.set(null);

    this.admin
      .creerMedecin({ nom, prenom, email, specialiteId, dureeConsultationMinutes })
      .subscribe({
        next: (compte) => {
          this.enCours.set(false);
          this.compteCree.set(compte);
          // Le formulaire est vidé : rien ne rappelle le mot de passe si on
          // quitte la page, c'est voulu (affiché une seule fois).
          this.formulaire.reset();
          this.chargerMedecins();
        },
        error: (reponse) => {
          this.enCours.set(false);
          // RG-10 (email déjà utilisé) ou spécialité inconnue : le serveur
          // répond, on affiche son message tel quel.
          this.erreur.set(reponse?.error?.message ?? 'La création a échoué, réessayez.');
        },
      });
  }

  fermerApercu(): void {
    this.compteCree.set(null);
  }
}
