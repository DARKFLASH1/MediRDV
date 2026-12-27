import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatSelectModule } from '@angular/material/select';
import {
  DemandeDisponibilite,
  Disponibilite,
  DisponibiliteService,
} from '../disponibilite/disponibilite.service';

/** Jours de la semaine (RG-13 : 1 = lundi … 7 = dimanche). */
export const JOURS = [
  { valeur: 1, nom: 'Lundi' },
  { valeur: 2, nom: 'Mardi' },
  { valeur: 3, nom: 'Mercredi' },
  { valeur: 4, nom: 'Jeudi' },
  { valeur: 5, nom: 'Vendredi' },
  { valeur: 6, nom: 'Samedi' },
  { valeur: 7, nom: 'Dimanche' },
] as const;

/** Heure locale au format `HH:mm` (celui des champs heure du navigateur). */
const FORMAT_HEURE = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;

/**
 * Mes disponibilités (M1, sprint S3) : page du médecin pour définir ses
 * plages hebdomadaires. Route protégée par `gardeConnexion` avec le rôle
 * MEDECIN (RG-12) — le serveur revérifie et ne manipule que SES plages.
 *
 * RG-08 (chevauchement, durée) est refusé par le serveur : son message
 * s'affiche tel quel. RG-09 est rappelé en permanence et à chaque
 * suppression : modifier ou supprimer une plage n'annule jamais un
 * rendez-vous déjà pris (le décompte exact viendra en S4).
 */
@Component({
  selector: 'app-disponibilites',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatListModule,
    MatButtonModule,
  ],
  styleUrl: './disponibilites.page.scss',
  templateUrl: './disponibilites.page.html',
})
export class DisponibilitesPage implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly disponibilites = inject(DisponibiliteService);

  readonly jours = JOURS;
  readonly liste = signal<Disponibilite[]>([]);
  readonly enCours = signal(false);
  readonly erreur = signal<string | null>(null);
  /** Message positif après une écriture (avec le rappel RG-09). */
  readonly information = signal<string | null>(null);
  /** Plage en cours de modification (null = mode ajout). */
  readonly enEdition = signal<number | null>(null);
  /** Plage dont la suppression est en attente de confirmation (RG-09). */
  readonly aConfirmer = signal<number | null>(null);

  readonly formulaire = this.fb.nonNullable.group({
    jourSemaine: [1, [Validators.required, Validators.min(1), Validators.max(7)]],
    heureDebut: ['', [Validators.required, Validators.pattern(FORMAT_HEURE)]],
    heureFin: ['', [Validators.required, Validators.pattern(FORMAT_HEURE)]],
  });

  ngOnInit(): void {
    this.recharger();
  }

  recharger(): void {
    this.disponibilites.lister().subscribe({
      next: (liste) => this.liste.set(liste),
      error: () => this.erreur.set('Impossible de charger vos disponibilités.'),
    });
  }

  creer(): void {
    this.enregistrer();
  }

  commencerEdition(disponibilite: Disponibilite): void {
    this.erreur.set(null);
    this.information.set(null);
    this.aConfirmer.set(null);
    this.enEdition.set(disponibilite.id);
    this.formulaire.setValue({
      jourSemaine: disponibilite.jourSemaine,
      heureDebut: disponibilite.heureDebut,
      heureFin: disponibilite.heureFin,
    });
  }

  annulerEdition(): void {
    this.enEdition.set(null);
    this.formulaire.reset({ jourSemaine: 1, heureDebut: '', heureFin: '' });
  }

  private enregistrer(): void {
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }

    this.enCours.set(true);
    this.erreur.set(null);
    this.information.set(null);

    const demande: DemandeDisponibilite = this.formulaire.getRawValue();
    const edition = this.enEdition();
    const appel =
      edition === null
        ? this.disponibilites.creer(demande)
        : this.disponibilites.modifier(edition, demande);

    appel.subscribe({
      next: () => {
        this.enCours.set(false);
        this.enEdition.set(null);
        this.formulaire.reset({ jourSemaine: 1, heureDebut: '', heureFin: '' });
        // RG-09 : l'avertissement accompagne chaque écriture.
        this.information.set(
          edition === null
            ? 'Plage enregistrée. Vos rendez-vous déjà pris sont conservés (RG-09).'
            : 'Plage modifiée. Vos rendez-vous déjà pris sont conservés (RG-09).',
        );
        this.recharger();
      },
      error: (reponse) => {
        this.enCours.set(false);
        // RG-08 (chevauchement, durée) vient du serveur, avec sa référence.
        this.erreur.set(reponse?.error?.message ?? "L'enregistrement a échoué, réessayez.");
      },
    });
  }

  /** Demande de suppression : on affiche d'abord l'avertissement RG-09. */
  demanderSuppression(disponibilite: Disponibilite): void {
    this.erreur.set(null);
    this.information.set(null);
    this.aConfirmer.set(disponibilite.id);
  }

  annulerSuppression(): void {
    this.aConfirmer.set(null);
  }

  supprimer(disponibilite: Disponibilite): void {
    this.enCours.set(true);
    this.erreur.set(null);

    this.disponibilites.supprimer(disponibilite.id).subscribe({
      next: () => {
        this.enCours.set(false);
        this.aConfirmer.set(null);
        // RG-09 : seule la plage disparaît.
        this.information.set('Plage supprimée. Vos rendez-vous déjà pris sont conservés (RG-09).');
        this.recharger();
      },
      error: (reponse) => {
        this.enCours.set(false);
        this.aConfirmer.set(null);
        this.erreur.set(reponse?.error?.message ?? 'La suppression a échoué, réessayez.');
      },
    });
  }

  nomJour(jourSemaine: number): string {
    return this.jours[jourSemaine - 1]?.nom ?? `Jour ${jourSemaine}`;
  }
}
