import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog } from '@angular/material/dialog';
import { MatTabsModule } from '@angular/material/tabs';
import { RouterLink } from '@angular/router';
import { MesRendezVous, RendezVous, RendezVousService } from './rendez-vous.service';
import { DialogueConfirmation } from './dialogue-confirmation';
import { DialogueReport } from './dialogue-report';

/** Délai minimal avant le début pour annuler ou reporter (RG-02, miroir du serveur). */
const DELAI_MODIFICATION_MS = 2 * 60 * 60 * 1000;

type Onglet = 'avenir' | 'passes';

/**
 * Mes rendez-vous (P7, sprint S4) : deux onglets « À venir » et « Passés »
 * alimentés par `GET /api/rendez-vous`, avec médecin, spécialité, date, heure
 * locale du fuseau de la clinique (RG-13), motif et statut.
 *
 * Les boutons « Reporter » et « Annuler » ne sont actifs que pour un
 * rendez-vous RESERVE ou CONFIRME commençant dans au moins 2 h (RG-02) : ce
 * verrou d'affichage est un confort, le serveur reste seul juge des règles
 * (RG-12 compris : un patient ne voit que ses propres rendez-vous).
 */
@Component({
  selector: 'app-mes-rendez-vous',
  imports: [MatCardModule, MatButtonModule, MatTabsModule, RouterLink],
  styleUrl: './mes-rendez-vous.page.scss',
  templateUrl: './mes-rendez-vous.page.html',
})
export class MesRendezVousPage implements OnInit {
  private readonly rendezVousService = inject(RendezVousService);
  private readonly dialogue = inject(MatDialog);

  readonly donnees = signal<MesRendezVous | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly message = signal<string | null>(null);
  readonly erreurAction = signal<string | null>(null);
  readonly actionEnCours = signal(false);
  readonly onglet = signal<Onglet>('avenir');

  readonly fuseau = computed(() => this.donnees()?.fuseau ?? 'Europe/Paris');

  ngOnInit(): void {
    this.charger();
  }

  /** Recharge les rendez-vous du patient connecté (P7). */
  charger(): void {
    this.erreur.set(null);
    this.rendezVousService.lister().subscribe({
      next: (liste) => this.donnees.set(liste),
      error: () => this.erreur.set('Impossible de charger vos rendez-vous, réessayez plus tard.'),
    });
  }

  changerOnglet(index: number): void {
    this.onglet.set(index === 1 ? 'passes' : 'avenir');
  }

  /** Seuls RESERVE et CONFIRME peuvent être annulés ou reportés (RG-04). */
  estModifiable(rendezVous: RendezVous): boolean {
    return rendezVous.statut === 'RESERVE' || rendezVous.statut === 'CONFIRME';
  }

  /**
   * RG-02 : la modification est possible jusqu'à 2 h avant le début
   * (exactement 2 h accepté, comme côté serveur).
   */
  peutModifier(rendezVous: RendezVous): boolean {
    return new Date(rendezVous.debut).getTime() - Date.now() >= DELAI_MODIFICATION_MS;
  }

  demanderAnnulation(rendezVous: RendezVous): void {
    const message = `Dr ${rendezVous.prenomMedecin} ${rendezVous.nomMedecin} (${rendezVous.specialite}), le ${this.dateHeure(rendezVous.debut)} — motif : ${rendezVous.motif}. Le créneau redeviendra libre.`;
    this.dialogue
      .open(DialogueConfirmation, {
        data: {
          titre: 'Annuler ce rendez-vous ?',
          message,
          libelleAnnuler: 'Garder le rendez-vous',
          libelleConfirmer: 'Oui, annuler',
        },
        width: '32rem',
      })
      .afterClosed()
      .subscribe((confirme) => {
        if (confirme) {
          this.annuler(rendezVous);
        }
      });
  }

  private annuler(rendezVous: RendezVous): void {
    if (this.actionEnCours()) {
      return;
    }
    this.actionEnCours.set(true);
    this.erreurAction.set(null);
    this.message.set(null);
    this.rendezVousService.annuler(rendezVous.id).subscribe({
      next: () => {
        this.actionEnCours.set(false);
        this.message.set('Rendez-vous annulé : le créneau est de nouveau libre.');
        this.charger();
      },
      error: (reponse) => {
        this.actionEnCours.set(false);
        this.erreurAction.set(
          reponse?.error?.message ?? "Impossible d'annuler ce rendez-vous, réessayez.",
        );
        this.charger();
      },
    });
  }

  ouvrirReport(rendezVous: RendezVous): void {
    this.dialogue
      .open(DialogueReport, {
        data: { rendezVous, fuseau: this.fuseau() },
        width: '36rem',
      })
      .afterClosed()
      .subscribe((nouveau: RendezVous | undefined) => {
        if (nouveau) {
          this.erreurAction.set(null);
          this.message.set(
            `Rendez-vous reporté : Dr ${nouveau.prenomMedecin} ${nouveau.nomMedecin}, le ${this.dateHeure(nouveau.debut)}.`,
          );
          this.charger();
        }
      });
  }

  statutLibelle(statut: RendezVous['statut']): string {
    switch (statut) {
      case 'RESERVE':
        return 'Réservé';
      case 'CONFIRME':
        return 'Confirmé';
      case 'ARRIVE':
        return 'Arrivé';
      case 'TERMINE':
        return 'Terminé';
      case 'ANNULE':
        return 'Annulé';
      case 'ABSENT':
        return 'Absent';
    }
  }

  /** Jour du mois dans le fuseau de la clinique (RG-13). */
  jour(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      day: 'numeric',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }

  /** Mois abrégé dans le fuseau de la clinique (RG-13). */
  mois(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      month: 'short',
      timeZone: this.fuseau(),
    })
      .format(new Date(instantUtc))
      .replace('.', '');
  }

  /** Date complète en heure locale : « lundi 4 janvier 2027 ». */
  dateLongue(instantUtc: string): string {
    const libelle = new Intl.DateTimeFormat('fr-FR', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      year: 'numeric',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
    return libelle.charAt(0).toUpperCase() + libelle.slice(1);
  }

  /** Heure locale `HH:MM` dans le fuseau de la clinique (RG-13). */
  heure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }

  /** Plage horaire locale du rendez-vous : « 09:00 – 09:30 ». */
  plageHoraire(rendezVous: RendezVous): string {
    return `${this.heure(rendezVous.debut)} – ${this.heure(rendezVous.fin)}`;
  }

  /** Date et heure locales complètes, pour les messages de confirmation. */
  dateHeure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      dateStyle: 'full',
      timeStyle: 'short',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }
}
