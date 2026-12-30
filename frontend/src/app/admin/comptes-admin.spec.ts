import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ComptesAdminComponent } from './comptes-admin';

describe('ComptesAdminComponent', () => {
  let httpTesting: HttpTestingController;

  const COMPTES = [
    {
      id: 1,
      email: 'admin@example.fr',
      nom: 'Admin',
      prenom: 'Super',
      role: 'ADMIN',
      actif: true,
    },
    {
      id: 7,
      email: 'claire@example.fr',
      nom: 'Martin',
      prenom: 'Claire',
      role: 'SECRETAIRE',
      actif: true,
    },
    {
      id: 9,
      email: 'karim@example.fr',
      nom: 'Benali',
      prenom: 'Karim',
      role: 'MEDECIN',
      actif: false,
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ComptesAdminComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  function charger(): ComptesAdminComponent {
    const fixture = TestBed.createComponent(ComptesAdminComponent);
    fixture.detectChanges();
    httpTesting.expectOne('/api/admin/comptes').flush(COMPTES);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('liste tous les comptes, désactivés compris (RG-17)', () => {
    const composant = charger();

    expect(composant.liste()).toHaveLength(3);
    expect(composant.liste().map((c) => c.actif)).toEqual([true, true, false]);
  });

  it('désactive un compte actif puis recharge la liste', () => {
    const composant = charger();

    composant.changerActivation(composant.liste()[1]);

    const requete = httpTesting.expectOne('/api/admin/comptes/7');
    expect(requete.request.method).toBe('PATCH');
    expect(requete.request.body).toEqual({ actif: false });
    requete.flush({ ...COMPTES[1], actif: false });

    // La liste est rechargée pour montrer l'état à jour.
    httpTesting
      .expectOne('/api/admin/comptes')
      .flush([COMPTES[0], { ...COMPTES[1], actif: false }, COMPTES[2]]);
  });

  it('réactive un compte désactivé', () => {
    const composant = charger();

    composant.changerActivation(composant.liste()[2]);

    const requete = httpTesting.expectOne('/api/admin/comptes/9');
    expect(requete.request.method).toBe('PATCH');
    expect(requete.request.body).toEqual({ actif: true });
    requete.flush({ ...COMPTES[2], actif: true });

    httpTesting.expectOne('/api/admin/comptes').flush(COMPTES);
  });

  it('affiche le refus du serveur (propre compte ou rendez-vous à venir, RG-17)', () => {
    const composant = charger();

    composant.changerActivation(composant.liste()[0]);

    httpTesting
      .expectOne('/api/admin/comptes/1')
      .flush(
        { message: 'Vous ne pouvez pas désactiver votre propre compte', code: 'RG-17' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(composant.erreur()).toBe('Vous ne pouvez pas désactiver votre propre compte');
    // La liste n'a pas bougé : le compte est toujours actif.
    expect(composant.liste()[0].actif).toBe(true);
  });

  it('affiche le refus quand un médecin a des rendez-vous à venir (RG-17)', () => {
    const composant = charger();
    // On simule un médecin actif.
    composant.liste.set([COMPTES[0], { ...COMPTES[2], actif: true }]);

    composant.changerActivation(composant.liste()[1]);

    httpTesting.expectOne('/api/admin/comptes/9').flush(
      {
        message: "Ce médecin a 2 rendez-vous actifs à venir : désactivez-les d'abord",
        code: 'RG-17',
      },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(composant.erreur()).toContain('2 rendez-vous');
  });
});
