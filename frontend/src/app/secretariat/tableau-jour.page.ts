import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { MedecinResume, MedecinService } from '../medecin/medecin.service';
import { BadgeStatut } from '../rendezvous/badge-statut';
import { DialogueConfirmation } from '../rendezvous/dialogue-confirmation';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { libelleStatut, StatutRendezVous } from '../rendezvous/statut-rendez-vous';
import { SecretariatService, TableauJour } from './secretariat.service';

/**
 * Tableau du jour du secrétariat (SE1 à SE4, sprint S5) : les rendez-vous de
 * tous les médecins, triés par heure, avec un filtre par médecin et par
 * statut, et les actions d'arrivée, d'absence puis de changement de statut
 * (confirmer, terminer, annuler). Les instants UTC du serveur sont affichés
 * dans le fuseau de la clinique (RG-13) et le serveur reste seul juge des
 * rôles (RG-12) et des transitions (RG-04).
 */
@Component({
  selector: 'app-tableau-jour',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatSelectModule,
    BadgeStatut,
    RouterLink,
  ],
  templateUrl: './tableau-jour.page.html',
  styleUrl: './tableau-jour.page.scss',
})
export class TableauJourPage implements OnInit {
  private readonly secretariat = inject(SecretariatService);
  private readonly medecinService = inject(MedecinService);
  private readonly dialogue = inject(MatDialog);

  readonly tableau = signal<TableauJour | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly chargement = signal(false);
  readonly listeMedecins = signal<MedecinResume[]>([]);
  /** Refus serveur du dernier marquage d'arrivée ou d'absence (SE2, SE3). */
  readonly erreurAction = signal<string | null>(null);
  readonly actionEnCours = signal(false);

  /** Filtres du tableau : vide = tous les médecins / tous les statuts. */
  readonly filtres = new FormGroup({
    medecinId: new FormControl<number | ''>('', { nonNullable: true }),
    statut: new FormControl<StatutRendezVous | ''>('', { nonNullable: true }),
  });

  /** Date affichée, ou null = aujourd'hui (défaut côté serveur). */
  readonly date = signal<string | null>(null);

  readonly STATUTS: StatutRendezVous[] = [
    'RESERVE',
    'CONFIRME',
    'ARRIVE',
    'TERMINE',
    'ANNULE',
    'ABSENT',
  ];
  readonly libelleStatut = libelleStatut;

  readonly fuseau = computed(() => this.tableau()?.fuseau ?? 'Europe/Paris');
  readonly periode = computed(() => {
    const tableau = this.tableau();
    return tableau ? libelleJour(tableau.date) : '';
  });
  readonly nbRendezVous = computed(() => this.tableau()?.rendezVous.length ?? 0);

  constructor() {
    // Un changement de filtre recharge immédiatement le tableau (SE1).
    this.filtres.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => this.charger());
  }

  ngOnInit(): void {
    this.charger();
    this.medecinService.lister().subscribe({
      next: (liste) => this.listeMedecins.set(liste),
      // Le filtre médecin reste utilisable sans la liste déroulante.
      error: () => this.listeMedecins.set([]),
    });
  }

  charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.erreurAction.set(null);
    const { medecinId, statut } = this.filtres.getRawValue();
    this.secretariat.charger(this.date(), medecinId || null, statut || null).subscribe({
      next: (tableau) => {
        this.chargement.set(false);
        this.tableau.set(tableau);
      },
      error: () => {
        this.chargement.set(false);
        this.erreur.set('Impossible de charger les rendez-vous du jour, réessayez plus tard.');
      },
    });
  }

  aujourdhui(): void {
    if (this.date() === null) {
      return;
    }
    this.date.set(null);
    this.charger();
  }

  precedent(): void {
    this.date.set(decalerJours(this.dateAffichee(), -1));
    this.charger();
  }

  suivant(): void {
    this.date.set(decalerJours(this.dateAffichee(), 1));
    this.charger();
  }

  /**
   * Marque un patient comme arrivé (SE2, RG-04, RG-07, RG-16) ou absent
   * (SE3, RG-04, RG-07 : jour du rendez-vous et heure de début dépassée) :
   * le tableau est rechargé pour afficher le nouveau statut ; un refus du
   * serveur s'affiche sans modifier la ligne.
   */
  marquerArrive(rdv: RendezVous): void {
    this.appelerAction(
      rdv,
      () => this.secretariat.marquerArrive(rdv.id),
      'Impossible de marquer ce patient comme arrivé, réessayez.',
    );
  }

  marquerAbsent(rdv: RendezVous): void {
    this.appelerAction(
      rdv,
      () => this.secretariat.marquerAbsent(rdv.id),
      'Impossible de marquer ce patient comme absent, réessayez.',
    );
  }

  /**
   * Confirme un rendez-vous réservé (SE4, RG-04 : RESERVE → CONFIRME) :
   * le tableau est rechargé, un refus du serveur s'affiche sans modifier la
   * ligne.
   */
  confirmer(rdv: RendezVous): void {
    this.appelerAction(
      rdv,
      () => this.secretariat.changerStatut(rdv.id, 'CONFIRME'),
      'Impossible de confirmer ce rendez-vous, réessayez.',
    );
  }

  /** Termine un rendez-vous arrivé (SE4, RG-04 : ARRIVE → TERMINE). */
  terminer(rdv: RendezVous): void {
    this.appelerAction(
      rdv,
      () => this.secretariat.changerStatut(rdv.id, 'TERMINE'),
      'Impossible de terminer ce rendez-vous, réessayez.',
    );
  }

  /**
   * Annule un rendez-vous réservé ou confirmé après confirmation (SE4,
   * RG-04) — la secrétaire n'est pas soumise au délai de 2 h de RG-02.
   */
  annuler(rdv: RendezVous): void {
    const message = `${rdv.prenomPatient} ${rdv.nomPatient}, ${this.plageHoraire(rdv)} avec Dr ${rdv.prenomMedecin} ${rdv.nomMedecin} — motif : ${rdv.motif}. Le créneau redeviendra libre.`;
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
          this.appelerAction(
            rdv,
            () => this.secretariat.changerStatut(rdv.id, 'ANNULE'),
            "Impossible d'annuler ce rendez-vous, réessayez.",
          );
        }
      });
  }

  private appelerAction(
    rdv: RendezVous,
    appel: () => ReturnType<SecretariatService['marquerArrive']>,
    messageParDefaut: string,
  ): void {
    if (this.actionEnCours()) {
      return;
    }
    this.actionEnCours.set(true);
    this.erreurAction.set(null);
    appel().subscribe({
      next: () => {
        this.actionEnCours.set(false);
        this.charger();
      },
      error: (reponse) => {
        this.actionEnCours.set(false);
        this.erreurAction.set(reponse?.error?.message ?? messageParDefaut);
      },
    });
  }

  /** RG-04 : seuls RESERVE et CONFIRME passent à ARRIVE ou à ABSENT. */
  estMarquable(statut: StatutRendezVous): boolean {
    return statut === 'RESERVE' || statut === 'CONFIRME';
  }

  /** RG-04 : RESERVE et CONFIRME peuvent être annulés par le secrétariat. */
  estAnnulable(statut: StatutRendezVous): boolean {
    return statut === 'RESERVE' || statut === 'CONFIRME';
  }

  /** RG-07 : l'arrivée ne se marque que le jour du rendez-vous. */
  estLeJourAffiche(): boolean {
    return this.tableau()?.date === dateAujourdhui(this.fuseau());
  }

  /**
   * RG-07 : raison pour laquelle le bouton « Absent » est désactivé — autre
   * jour que celui affiché, ou heure de début pas encore atteinte — ou null
   * si l'absence peut être marquée.
   */
  motifAbsentDesactive(rdv: RendezVous): string | null {
    if (!this.estLeJourAffiche()) {
      return 'Absence possible le jour du rendez-vous seulement (RG-07)';
    }
    if (Date.now() <= Date.parse(rdv.debut)) {
      return "Absence possible après l'heure de début du rendez-vous (RG-07)";
    }
    return null;
  }

  /** Date effectivement affichée : celle de la réponse, sinon aujourd'hui. */
  private dateAffichee(): string {
    return this.tableau()?.date ?? dateAujourdhui(this.fuseau());
  }

  heure(instantUtc: string): string {
    return new Intl.DateTimeFormat('fr-FR', {
      hour: '2-digit',
      minute: '2-digit',
      timeZone: this.fuseau(),
    }).format(new Date(instantUtc));
  }

  plageHoraire(rdv: TableauJour['rendezVous'][number]): string {
    return `${this.heure(rdv.debut)} – ${this.heure(rdv.fin)}`;
  }
}

function libelleJour(date: string): string {
  const libelle = new Intl.DateTimeFormat('fr-FR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${date}T12:00:00Z`));
  return libelle.charAt(0).toUpperCase() + libelle.slice(1);
}

function decalerJours(date: string, jours: number): string {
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
