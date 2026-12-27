import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatListModule } from '@angular/material/list';
import { RouterLink } from '@angular/router';
import { MedecinResume, MedecinService } from '../medecin/medecin.service';

/**
 * Catalogue des médecins (P3, sprint S3) : la porte d'entrée vers un profil
 * et ses créneaux libres. Route protégée par `gardeConnexion` avec le rôle
 * PATIENT — le serveur, lui, exige seulement une authentification (RG-12).
 *
 * La recherche insensible aux accents arrive avec P2 (issue #14) : ici, la
 * liste complète, rien de plus.
 */
@Component({
  selector: 'app-medecins',
  imports: [MatCardModule, MatListModule, MatButtonModule, RouterLink],
  styleUrl: './medecins.page.scss',
  templateUrl: './medecins.page.html',
})
export class MedecinsPage implements OnInit {
  private readonly medecins = inject(MedecinService);

  readonly liste = signal<MedecinResume[]>([]);
  readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.medecins.lister().subscribe({
      next: (liste) => this.liste.set(liste),
      error: () => this.erreur.set('Impossible de charger les médecins, réessayez.'),
    });
  }
}
