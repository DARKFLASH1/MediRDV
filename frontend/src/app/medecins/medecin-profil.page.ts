import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Creneau, CreneauxMedecin, MedecinService } from '../medecin/medecin.service';
import { RendezVous, RendezVousService } from '../rendezvous/rendez-vous.service';

/** Créneau choisi par le patient avant confirmation. */
interface SelectionCreneau {
  /** Date locale `AAAA-MM-JJ` dans le fuseau de la clinique. */
  date: string;
  creneau: Creneau;
  /** Heure locale déjà formatée, pour le récapitulatif. */
  heure: string;
}

/**
 * Profil d'un médecin et ses créneaux libres (P3, sprint S3 ; réservation P4,
 * sprint S4) : la page que le patient ouvre pour choisir un horaire puis
 * réserver.
 *
 * Le serveur a déjà tout calculé (RG-05 : créneaux à venir, dans l'horizon,
 * non occupés) et a renvoyé les instants en UTC avec le fuseau de la clinique
 * (RG-13) : ici on affiche l'heure locale, groupée par jour. Le patient
 * sélectionne un créneau, saisit un motif (RG-14) et valide ; le serveur crée
 * le rendez-vous RESERVE et l'historise (RG-16). En cas de conflit (RG-01,
 * RG-03) il invite à choisir un autre créneau et la liste est rechargée.
 */
@Component({
  selector: 'app-medecin-profil',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
  ],
  styleUrl: './medecin-profil.page.scss',
  templateUrl: './medecin-profil.page.html',
})
export class MedecinProfilPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly medecins = inject(MedecinService);
  private readonly rendezVousService = inject(RendezVousService);
  private readonly fb = inject(FormBuilder);

  readonly profil = signal<CreneauxMedecin | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly selection = signal<SelectionCreneau | null>(null);
  readonly erreurReservation = signal<string | null>(null);
  readonly envoiEnCours = signal(false);
  readonly confirmation = signal<RendezVous | null>(null);

  readonly formulaire = this.fb.nonNullable.group({
    motif: ['', [Validators.required, Validators.maxLength(255)]],
  });

  private medecinId: number | null = null;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.erreur.set('Médecin introuvable.');
      return;
    }
    this.medecinId = id;
    this.chargerProfil();
  }

  private chargerProfil(): void {
    if (this.medecinId === null) {
      return;
    }
    this.medecins.creneaux(this.medecinId).subscribe({
      next: (profil) => this.profil.set(profil),
      error: (reponse) =>
        this.erreur.set(reponse?.error?.message ?? 'Impossible de charger ce profil.'),
    });
  }

  /** Recharge uniquement les créneaux après une réservation ou un conflit. */
  private rechargerCreneaux(): void {
    if (this.medecinId === null) {
      return;
    }
    this.medecins.creneaux(this.medecinId).subscribe({
      next: (profil) => this.profil.set(profil),
      error: () => undefined,
    });
  }

  selectionner(date: string, creneau: Creneau, heure: string): void {
    this.selection.set({ date, creneau, heure });
    this.erreurReservation.set(null);
    this.confirmation.set(null);
    this.formulaire.reset({ motif: '' });
  }

  annulerSelection(): void {
    this.selection.set(null);
    this.erreurReservation.set(null);
  }

  /** Réserve le créneau sélectionné avec le motif saisi (P4, RG-14). */
  reserver(): void {
    const choix = this.selection();
    const profil = this.profil();
    if (!choix || !profil || this.envoiEnCours()) {
      return;
    }
    const motif = this.formulaire.getRawValue().motif.trim();
    if (!motif) {
      this.formulaire.controls.motif.markAsTouched();
      this.erreurReservation.set('Le motif de consultation est obligatoire (RG-14).');
      return;
    }
    if (motif.length > 255) {
      this.formulaire.controls.motif.markAsTouched();
      this.erreurReservation.set('Le motif fait 255 caractères maximum (RG-14).');
      return;
    }

    this.envoiEnCours.set(true);
    this.erreurReservation.set(null);
    this.rendezVousService
      .reserver({ medecinId: profil.medecinId, debut: choix.creneau.debut, motif })
      .subscribe({
        next: (rendezVous) => {
          this.envoiEnCours.set(false);
          this.selection.set(null);
          this.formulaire.reset({ motif: '' });
          this.confirmation.set(rendezVous);
          // Le créneau réservé n'est plus libre (RG-05) : on recharge.
          this.rechargerCreneaux();
        },
        error: (reponse) => {
          this.envoiEnCours.set(false);
          this.erreurReservation.set(
            reponse?.error?.message ??
              reponse?.error?.champs?.[0]?.message ??
              'Impossible de réserver ce créneau, réessayez.',
          );
          if (reponse?.status === 409) {
            // RG-01 / RG-03 : le créneau vient d'être pris ou chevauche un
            // autre rendez-vous — on invite à en choisir un autre.
            this.selection.set(null);
            this.rechargerCreneaux();
          }
        },
      });
  }

  /** Heure locale d'un instant UTC, dans le fuseau renvoyé par l'API (RG-13). */
  heure(instantUtc: string, fuseau: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: fuseau,
    }).format(new Date(instantUtc));
  }

  /** Date et heure locales d'un instant UTC, pour la confirmation (RG-13). */
  dateHeure(instantUtc: string, fuseau: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      dateStyle: 'full',
      timeStyle: 'short',
      timeZone: fuseau,
    }).format(new Date(instantUtc));
  }

  /** Libellé d'une date locale `AAAA-MM-JJ` : « Lundi 4 janvier ». */
  libelleJour(date: string): string {
    // Midi UTC ne traverse jamais de changement de jour (RG-13).
    const libelle = new Intl.DateTimeFormat('fr-FR', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      timeZone: 'UTC',
    }).format(new Date(`${date}T12:00:00Z`));
    return libelle.charAt(0).toUpperCase() + libelle.slice(1);
  }
}
