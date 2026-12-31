import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { AgendaMedecin, AgendaMedecinService, VueAgenda } from './agenda-medecin.service';
import { BadgeStatut } from '../rendezvous/badge-statut';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { libelleStatut } from '../rendezvous/statut-rendez-vous';

const HEURE_DEBUT = 8;
const HEURE_FIN = 18;
const PAS_MINUTES = 30;
const NB_LIGNES = ((HEURE_FIN - HEURE_DEBUT) * 60) / PAS_MINUTES;

interface LigneHoraire {
  index: number;
  libelle: string;
}

/**
 * Agenda du médecin (M2, sprint S5) : grille CSS par jour ou semaine, blocs
 * à la hauteur de leur durée, panneau de détail au clic. Le serveur ne renvoie
 * que les rendez-vous actifs du médecin du jeton (RG-12) et les instants UTC
 * sont affichés dans le fuseau de la clinique (RG-13).
 */
@Component({
  selector: 'app-agenda-medecin',
  imports: [MatButtonModule, MatButtonToggleModule, BadgeStatut],
  templateUrl: './agenda-medecin.page.html',
  styleUrl: './agenda-medecin.page.scss',
})
export class AgendaMedecinPage implements OnInit {
  private readonly agendaService = inject(AgendaMedecinService);

  readonly agenda = signal<AgendaMedecin | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly chargement = signal(false);
  readonly vue = signal<VueAgenda>('SEMAINE');
  readonly selection = signal<RendezVous | null>(null);
  readonly actionEnCours = signal(false);
  readonly erreurAction = signal<string | null>(null);

  readonly fuseau = computed(() => this.agenda()?.fuseau ?? 'Europe/Paris');
  readonly jours = computed(() => {
    const a = this.agenda();
    return a ? joursEntre(a.dateDebut, a.dateFin) : [];
  });
  readonly lignes: LigneHoraire[] = Array.from({ length: NB_LIGNES }, (_, index) => {
    const minutes = HEURE_DEBUT * 60 + index * PAS_MINUTES;
    const heures = String(Math.floor(minutes / 60)).padStart(2, '0');
    const mins = String(minutes % 60).padStart(2, '0');
    return { index, libelle: `${heures}:${mins}` };
  });
  readonly nbLignes = NB_LIGNES;
  readonly libelleStatut = libelleStatut;

  ngOnInit(): void {
    this.charger();
  }

  charger(date?: string, vue: VueAgenda = this.vue()): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.agendaService.charger(date, vue).subscribe({
      next: (agenda) => {
        this.chargement.set(false);
        this.vue.set(agenda.vue);
        this.agenda.set(agenda);
        const courante = this.selection();
        if (courante && !agenda.rendezVous.some((rdv) => rdv.id === courante.id)) {
          this.selection.set(null);
        }
      },
      error: () => {
        this.chargement.set(false);
        this.erreur.set("Impossible de charger l'agenda, réessayez plus tard.");
      },
    });
  }

  aujourdhui(): void {
    this.selection.set(null);
    this.charger(undefined, this.vue());
  }

  precedent(): void {
    const a = this.agenda();
    if (!a) {
      return;
    }
    this.selection.set(null);
    this.charger(decalerDate(a.dateDebut, a.vue === 'JOUR' ? -1 : -7), a.vue);
  }

  suivant(): void {
    const a = this.agenda();
    if (!a) {
      return;
    }
    this.selection.set(null);
    this.charger(decalerDate(a.dateDebut, a.vue === 'JOUR' ? 1 : 7), a.vue);
  }

  changerVue(vue: VueAgenda): void {
    if (vue === this.vue()) {
      return;
    }
    const a = this.agenda();
    this.selection.set(null);
    this.charger(a?.dateDebut, vue);
  }

  selectionner(rdv: RendezVous): void {
    this.erreurAction.set(null);
    this.selection.set(rdv);
  }

  fermerPanneau(): void {
    this.erreurAction.set(null);
    this.selection.set(null);
  }

  /**
   * Clôture la consultation d'un rendez-vous ARRIVE (M3, RG-04, RG-16) :
   * le rendez-vous TERMINE n'est plus actif, le rechargement le retire de la
   * grille et referme le panneau. Le serveur reste seul juge des règles.
   */
  terminer(rdv: RendezVous): void {
    if (this.actionEnCours()) {
      return;
    }
    this.actionEnCours.set(true);
    this.erreurAction.set(null);
    this.agendaService.terminer(rdv.id).subscribe({
      next: () => {
        this.actionEnCours.set(false);
        this.charger(this.agenda()?.dateDebut, this.vue());
      },
      error: (reponse) => {
        this.actionEnCours.set(false);
        this.erreurAction.set(
          reponse?.error?.message ?? 'Impossible de clôturer cette consultation, réessayez.',
        );
      },
    });
  }

  estAujourdhui(date: string): boolean {
    return date === dateAujourdhui(this.fuseau());
  }

  nomJour(date: string): string {
    const libelle = new Intl.DateTimeFormat('fr-FR', {
      weekday: 'short',
      day: 'numeric',
      timeZone: 'UTC',
    }).format(new Date(`${date}T12:00:00Z`));
    return libelle.charAt(0).toUpperCase() + libelle.slice(1);
  }

  libelleJour(date: string): string {
    const libelle = new Intl.DateTimeFormat('fr-FR', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      year: 'numeric',
      timeZone: 'UTC',
    }).format(new Date(`${date}T12:00:00Z`));
    return libelle.charAt(0).toUpperCase() + libelle.slice(1);
  }

  libellePeriode(): string {
    const a = this.agenda();
    if (!a) {
      return '';
    }
    if (a.vue === 'JOUR') {
      return this.libelleJour(a.dateDebut);
    }
    const debut = new Date(`${a.dateDebut}T12:00:00Z`);
    const fin = new Date(`${a.dateFin}T12:00:00Z`);
    const memeMois =
      debut.getUTCMonth() === fin.getUTCMonth() && debut.getUTCFullYear() === fin.getUTCFullYear();
    if (memeMois) {
      const moisAnnee = new Intl.DateTimeFormat('fr-FR', {
        month: 'long',
        year: 'numeric',
        timeZone: 'UTC',
      }).format(debut);
      return `${debut.getUTCDate()} – ${fin.getUTCDate()} ${moisAnnee}`;
    }
    const format = new Intl.DateTimeFormat('fr-FR', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
      timeZone: 'UTC',
    });
    return `${format.format(debut)} – ${format.format(fin)}`;
  }

  heure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }

  plageHoraire(rdv: RendezVous): string {
    return `${this.heure(rdv.debut)} – ${this.heure(rdv.fin)}`;
  }

  dateHeure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      dateStyle: 'full',
      timeStyle: 'short',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }

  /** Colonne de grille du rendez-vous (1 = heures, 2+ = jours). */
  colonne(rdv: RendezVous): number {
    const jour = dateLocale(rdv.debut, this.fuseau());
    const index = this.jours().indexOf(jour);
    return index >= 0 ? index + 2 : 2;
  }

  /** Position et hauteur du bloc, en lignes de 30 minutes. */
  rangeRdv(rdv: RendezVous): string {
    const debut = minutesLocales(rdv.debut, this.fuseau());
    const fin = minutesLocales(rdv.fin, this.fuseau());
    const min = HEURE_DEBUT * 60;
    const max = HEURE_FIN * 60;
    const debutBorne = Math.min(Math.max(debut, min), max - PAS_MINUTES);
    const finBorne = Math.min(Math.max(fin, debutBorne + PAS_MINUTES), max);
    const ligne = (debutBorne - min) / PAS_MINUTES + 2;
    const span = Math.max(1, Math.ceil((finBorne - debutBorne) / PAS_MINUTES));
    return `${ligne} / span ${span}`;
  }

  estClique(rdv: RendezVous): boolean {
    return this.selection()?.id === rdv.id;
  }
}

function joursEntre(debut: string, fin: string): string[] {
  const jours: string[] = [];
  for (let date = debut; date <= fin; date = decalerDate(date, 1)) {
    jours.push(date);
  }
  return jours;
}

function decalerDate(date: string, jours: number): string {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + jours);
  return d.toISOString().slice(0, 10);
}

function dateAujourdhui(fuseau: string): string {
  const parties = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    timeZone: fuseau,
  }).formatToParts(new Date());
  const valeur = (type: string) => parties.find((p) => p.type === type)?.value ?? '';
  return `${valeur('year')}-${valeur('month')}-${valeur('day')}`;
}

function dateLocale(instantUtc: string, fuseau: string): string {
  const parties = new Intl.DateTimeFormat('en-CA', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    timeZone: fuseau,
  }).formatToParts(new Date(instantUtc));
  const valeur = (type: string) => parties.find((p) => p.type === type)?.value ?? '';
  return `${valeur('year')}-${valeur('month')}-${valeur('day')}`;
}

function minutesLocales(instantUtc: string, fuseau: string): number {
  const parties = new Intl.DateTimeFormat('en-GB', {
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
    timeZone: fuseau,
  }).formatToParts(new Date(instantUtc));
  const valeur = (type: string) => Number(parties.find((p) => p.type === type)?.value ?? 0);
  return valeur('hour') * 60 + valeur('minute');
}
