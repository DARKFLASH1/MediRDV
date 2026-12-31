import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import {
  Creneau,
  CreneauxMedecin,
  MedecinResume,
  MedecinService,
} from '../medecin/medecin.service';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { PatientResume, SecretariatService } from './secretariat.service';

/** Créneau choisi avant confirmation. */
interface SelectionCreneau {
  /** Date locale `AAAA-MM-JJ` dans le fuseau de la clinique. */
  date: string;
  creneau: Creneau;
  /** Heure locale déjà formatée, pour le récapitulatif. */
  heure: string;
}

/**
 * Réserver pour un patient qui appelle la clinique (SE5, sprint S5) : la
 * secrétaire retrouve le patient par son nom ou son email, choisit un
 * médecin et un créneau libre (calculés par le serveur, RG-05), saisit un
 * motif (RG-14) et valide — le rendez-vous est créé au statut RESERVE et
 * historisé avec la secrétaire comme auteur (RG-16).
 *
 * Un patient sans compte n'apparaît pas dans la recherche (point ouvert 3) :
 * il doit d'abord créer son compte. Les refus serveur (RG-01, RG-03,
 * RG-15) s'affichent sans modifier la sélection.
 */
@Component({
  selector: 'app-reservation-patient',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    RouterLink,
  ],
  templateUrl: './reservation-patient.page.html',
  styleUrl: './reservation-patient.page.scss',
})
export class ReservationPatientPage implements OnInit {
  private readonly secretariat = inject(SecretariatService);
  private readonly medecins = inject(MedecinService);
  private readonly fb = inject(FormBuilder);

  /** Terme de recherche saisi (nom, prénom ou email). */
  readonly recherche = new FormControl('', { nonNullable: true });

  /** Résultats de la dernière recherche ; null = pas encore recherché. */
  readonly patients = signal<PatientResume[] | null>(null);
  readonly rechercheEnCours = signal(false);
  readonly erreurRecherche = signal<string | null>(null);
  /** Patient choisi : tant qu'il est null, pas de réservation possible. */
  readonly patient = signal<PatientResume | null>(null);

  readonly listeMedecins = signal<MedecinResume[]>([]);
  readonly creneaux = signal<CreneauxMedecin | null>(null);
  readonly selection = signal<SelectionCreneau | null>(null);
  readonly confirmation = signal<RendezVous | null>(null);
  readonly erreurReservation = signal<string | null>(null);
  readonly envoiEnCours = signal(false);

  readonly formulaire = this.fb.nonNullable.group({
    motif: ['', [Validators.required, Validators.maxLength(255)]],
  });

  ngOnInit(): void {
    this.medecins.lister().subscribe({
      next: (liste) => this.listeMedecins.set(liste),
      // Le sélecteur reste utilisable sans la liste.
      error: () => this.listeMedecins.set([]),
    });
  }

  /** Étape 1 : recherche du patient appelant (SE5). */
  rechercher(): void {
    if (this.rechercheEnCours()) {
      return;
    }
    const terme = this.recherche.getRawValue().trim();
    if (terme.length < 2) {
      // Miroir du serveur : évite un aller-retour pour un refus évident.
      this.patients.set(null);
      this.erreurRecherche.set('Saisissez au moins 2 caractères (nom ou email).');
      return;
    }
    this.rechercheEnCours.set(true);
    this.erreurRecherche.set(null);
    this.secretariat.rechercherPatients(terme).subscribe({
      next: (liste) => {
        this.rechercheEnCours.set(false);
        this.patients.set(liste);
      },
      error: (reponse) => {
        this.rechercheEnCours.set(false);
        this.erreurRecherche.set(
          reponse?.error?.message ?? 'Impossible de rechercher un patient, réessayez.',
        );
      },
    });
  }

  choisirPatient(patient: PatientResume): void {
    this.patient.set(patient);
    this.confirmation.set(null);
    this.erreurReservation.set(null);
    this.selection.set(null);
    this.creneaux.set(null);
    this.formulaire.reset({ motif: '' });
  }

  /** Revenir à la recherche pour choisir un autre patient. */
  changerDePatient(): void {
    this.patient.set(null);
    this.selection.set(null);
    this.creneaux.set(null);
    this.confirmation.set(null);
    this.erreurReservation.set(null);
  }

  /** Étape 2 : chargement des créneaux libres du médecin choisi (RG-05). */
  changerMedecin(medecinId: number | ''): void {
    this.selection.set(null);
    this.confirmation.set(null);
    this.erreurReservation.set(null);
    if (!medecinId) {
      this.creneaux.set(null);
      return;
    }
    this.medecins.creneaux(medecinId).subscribe({
      next: (profil) => this.creneaux.set(profil),
      error: (reponse) => {
        this.creneaux.set(null);
        this.erreurReservation.set(
          reponse?.error?.message ?? 'Impossible de charger les créneaux de ce médecin.',
        );
      },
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

  /** Étape 3 : réservation pour le patient choisi (RG-14, RG-16). */
  reserver(): void {
    const patient = this.patient();
    const choix = this.selection();
    const profil = this.creneaux();
    if (!patient || !choix || !profil || this.envoiEnCours()) {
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
    this.secretariat
      .reserverPourPatient({
        patientId: patient.id,
        medecinId: profil.medecinId,
        debut: choix.creneau.debut,
        motif,
      })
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
            // RG-01 / RG-03 : le créneau vient d'être pris — on invite à en
            // choisir un autre.
            this.selection.set(null);
            this.rechargerCreneaux();
          }
        },
      });
  }

  /** Recharge les créneaux après une réservation ou un conflit. */
  private rechargerCreneaux(): void {
    const profil = this.creneaux();
    if (!profil) {
      return;
    }
    this.medecins.creneaux(profil.medecinId).subscribe({
      next: (maj) => this.creneaux.set(maj),
      error: () => undefined,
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
