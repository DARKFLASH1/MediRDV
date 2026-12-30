import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';

/** Données d'un dialogue de confirmation générique. */
export interface ConfirmationDonnees {
  titre: string;
  message: string;
  libelleAnnuler: string;
  libelleConfirmer: string;
}

/**
 * Petit dialogue de confirmation réutilisable (annulation d'un rendez-vous
 * notamment, P5). Renvoie `true` si l'utilisateur confirme, `false` sinon.
 */
@Component({
  selector: 'app-dialogue-confirmation',
  imports: [MatDialogModule, MatButtonModule],
  templateUrl: './dialogue-confirmation.html',
})
export class DialogueConfirmation {
  readonly donnees = inject<ConfirmationDonnees>(MAT_DIALOG_DATA);
  private readonly dialogue = inject(MatDialogRef<DialogueConfirmation, boolean>);

  fermer(confirme: boolean): void {
    this.dialogue.close(confirme);
  }
}
