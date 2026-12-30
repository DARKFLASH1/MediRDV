import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { Creneau, CreneauxMedecin, MedecinService } from '../medecin/medecin.service';
import { RendezVous, RendezVousService } from './rendez-vous.service';

/** Données du dialogue de report : le rendez-vous à déplacer et le fuseau. */
export interface ReporterDonnees {
  rendezVous: RendezVous;
  fuseau: string;
}

/**
 * Dialogue de report (P6, RG-06) : charge les créneaux libres du même médecin
 * et laisse le patient en choisir un nouveau. Le serveur applique les règles
 * (RG-02, RG-04, RG-06, RG-15, RG-01, RG-03) et renvoie le nouveau
 * rendez-vous, ou une erreur qui laisse l'ancien inchangé.
 */
@Component({
  selector: 'app-dialogue-report',
  imports: [MatDialogModule, MatButtonModule],
  templateUrl: './dialogue-report.html',
  styleUrl: './dialogue-report.scss',
})
export class DialogueReport implements OnInit {
  readonly donnees = inject<ReporterDonnees>(MAT_DIALOG_DATA);
  private readonly medecins = inject(MedecinService);
  private readonly rendezVousService = inject(RendezVousService);
  private readonly dialogue = inject(MatDialogRef<DialogueReport, RendezVous>);

  readonly profil = signal<CreneauxMedecin | null>(null);
  readonly selection = signal<Creneau | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly enCours = signal(false);

  ngOnInit(): void {
    this.chargerCreneaux();
  }

  private chargerCreneaux(): void {
    this.selection.set(null);
    this.medecins.creneaux(this.donnees.rendezVous.medecinId).subscribe({
      next: (profil) => this.profil.set(profil),
      error: () =>
        this.erreur.set('Impossible de charger les créneaux libres, réessayez plus tard.'),
    });
  }

  choisir(creneau: Creneau): void {
    this.selection.set(creneau);
    this.erreur.set(null);
  }

  confirmer(): void {
    const choix = this.selection();
    if (!choix || this.enCours()) {
      return;
    }
    this.enCours.set(true);
    this.erreur.set(null);
    this.rendezVousService
      .reporter(this.donnees.rendezVous.id, {
        medecinId: this.donnees.rendezVous.medecinId,
        debut: choix.debut,
      })
      .subscribe({
        next: (nouveau) => {
          this.enCours.set(false);
          this.dialogue.close(nouveau);
        },
        error: (reponse) => {
          this.enCours.set(false);
          this.erreur.set(
            reponse?.error?.message ??
              'Impossible de reporter ce rendez-vous, réessayez plus tard.',
          );
          if (reponse?.status === 409) {
            // Créneau pris entre-temps (RG-01 / RG-03) : on recharge la liste.
            this.chargerCreneaux();
          }
        },
      });
  }

  fermer(): void {
    this.dialogue.close();
  }

  /** Heure locale d'un instant UTC dans le fuseau de la clinique (RG-13). */
  heure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: this.donnees.fuseau,
    }).format(new Date(instantUtc));
  }

  /** Date et heure locales d'un instant UTC, pour le récapitulatif (RG-13). */
  dateHeure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      dateStyle: 'full',
      timeStyle: 'short',
      timeZone: this.donnees.fuseau,
    }).format(new Date(instantUtc));
  }

  /** Libellé d'une date locale `AAAA-MM-JJ` : « Lundi 4 janvier ». */
  libelleJour(date: string): string {
    const libelle = new Intl.DateTimeFormat('fr-FR', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      timeZone: 'UTC',
    }).format(new Date(`${date}T12:00:00Z`));
    return libelle.charAt(0).toUpperCase() + libelle.slice(1);
  }
}
