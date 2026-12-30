import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatListModule } from '@angular/material/list';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { MedecinResume, MedecinService } from '../medecin/medecin.service';

/**
 * Catalogue et recherche des médecins (P2, P3, sprint S3-S4) : la porte
 * d'entrée vers un profil et ses créneaux libres. Route protégée par
 * `gardeConnexion` avec le rôle PATIENT — le serveur, lui, exige seulement
 * une authentification (RG-12).
 *
 * La recherche filtre par spécialité et par nom sans tenir compte de la casse
 * ni des accents : le serveur applique le filtre et exclut les médecins
 * désactivés (RG-17). Une recherche sans correspondance affiche « Aucun
 * résultat ».
 */
@Component({
  selector: 'app-medecins',
  imports: [
    ReactiveFormsModule,
    MatCardModule,
    MatListModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    RouterLink,
  ],
  styleUrl: './medecins.page.scss',
  templateUrl: './medecins.page.html',
})
export class MedecinsPage implements OnInit {
  private readonly medecins = inject(MedecinService);
  private readonly fb = inject(FormBuilder);

  readonly liste = signal<MedecinResume[]>([]);
  /** Spécialités présentes dans le catalogue, pour la liste déroulante. */
  readonly specialites = signal<string[]>([]);
  readonly erreur = signal<string | null>(null);
  /** true dès qu'une recherche filtrée a été lancée (message « Aucun résultat »). */
  readonly rechercheLancee = signal(false);

  readonly filtres = this.fb.nonNullable.group({
    nom: [''],
    specialite: [''],
  });

  ngOnInit(): void {
    this.chargerCatalogue();
  }

  /** Catalogue complet : alimente la liste et les choix de spécialités. */
  chargerCatalogue(): void {
    this.erreur.set(null);
    this.rechercheLancee.set(false);
    this.medecins.lister().subscribe({
      next: (liste) => {
        this.liste.set(liste);
        this.specialites.set(
          [...new Set(liste.map((medecin) => medecin.specialite))].sort((a, b) =>
            a.localeCompare(b, 'fr'),
          ),
        );
      },
      error: () => this.erreur.set('Impossible de charger les médecins, réessayez.'),
    });
  }

  rechercher(): void {
    const { nom, specialite } = this.filtres.getRawValue();
    this.erreur.set(null);
    this.rechercheLancee.set(true);
    this.medecins
      .lister({ nom: nom.trim() || undefined, specialite: specialite || undefined })
      .subscribe({
        next: (liste) => this.liste.set(liste),
        error: () => this.erreur.set('Impossible de charger les médecins, réessayez.'),
      });
  }

  effacerFiltres(): void {
    this.filtres.reset({ nom: '', specialite: '' });
    this.chargerCatalogue();
  }
}
