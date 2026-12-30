import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatSidenavModule } from '@angular/material/sidenav';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth/auth.service';

interface EntreeMenu {
  libelle: string;
  lien: string;
}

/**
 * Layout commun aux espaces du personnel (médecin et secrétaire, S5) :
 * barre latérale de 256 px, entrées adaptées au rôle, identité et déconnexion.
 * Le rôle est vérifié par la garde de route et par le serveur (RG-12).
 */
@Component({
  selector: 'app-layout-personnel',
  imports: [MatSidenavModule, MatButtonModule, RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './layout-personnel.html',
  styleUrl: './layout-personnel.scss',
})
export class LayoutPersonnel {
  readonly auth = inject(AuthService);

  readonly entrees = computed<EntreeMenu[]>(() => {
    if (this.auth.aLeRole('MEDECIN')) {
      return [
        { libelle: 'Mon agenda', lien: '/medecin/agenda' },
        { libelle: 'Mes disponibilités', lien: '/disponibilites' },
      ];
    }
    if (this.auth.aLeRole('SECRETAIRE')) {
      return [{ libelle: 'Tableau du jour', lien: '/secretariat/jour' }];
    }
    return [];
  });

  readonly roleLibelle = computed(() => {
    if (this.auth.aLeRole('MEDECIN')) {
      return 'Médecin';
    }
    if (this.auth.aLeRole('SECRETAIRE')) {
      return 'Secrétaire';
    }
    return '';
  });
}
