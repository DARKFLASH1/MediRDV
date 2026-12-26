import { Component, inject } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { AuthService } from '../auth/auth.service';

/**
 * Espace administrateur : route protégée par la garde `gardeConnexion` avec le
 * rôle ADMIN (RG-12). Le contenu détaillé (création de comptes, spécialités)
 * arrivera avec les sprints S3 — cette page sert dès maintenant à vérifier que
 * la protection front + back fonctionne de bout en bout.
 */
@Component({
  selector: 'app-admin',
  imports: [MatCardModule],
  styleUrl: './admin.page.scss',
  templateUrl: './admin.page.html',
})
export class AdminPage {
  readonly auth = inject(AuthService);
}
