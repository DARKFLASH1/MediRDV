import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { CreneauxMedecin, MedecinService } from '../medecin/medecin.service';

/**
 * Profil d'un médecin et ses créneaux libres (P3, sprint S3) : la page que
 * le patient ouvre pour choisir un horaire.
 *
 * Le serveur a déjà tout calculé (RG-05 : créneaux à venir, dans l'horizon,
 * non occupés) et a renvoyé les instants en UTC avec le fuseau de la clinique
 * (RG-13) : ici on affiche l'heure locale, groupée par jour. « Aucun créneau »
 * couvre le médecin sans disponibilité comme celui dont tous les créneaux sont
 * passés — le réservation lui arrive en S4 (P4).
 */
@Component({
  selector: 'app-medecin-profil',
  imports: [MatCardModule, MatButtonModule, RouterLink],
  styleUrl: './medecin-profil.page.scss',
  templateUrl: './medecin-profil.page.html',
})
export class MedecinProfilPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly medecins = inject(MedecinService);

  readonly profil = signal<CreneauxMedecin | null>(null);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.erreur.set('Médecin introuvable.');
      return;
    }

    this.medecins.creneaux(id).subscribe({
      next: (profil) => this.profil.set(profil),
      error: (reponse) =>
        this.erreur.set(reponse?.error?.message ?? 'Impossible de charger ce profil.'),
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
