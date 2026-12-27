import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SpecialitesAdminComponent } from './specialites-admin';

describe('SpecialitesAdminComponent', () => {
  let httpTesting: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SpecialitesAdminComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  function charger(): SpecialitesAdminComponent {
    const fixture = TestBed.createComponent(SpecialitesAdminComponent);
    fixture.detectChanges();
    // Chargement initial de la liste.
    httpTesting.expectOne('/api/admin/specialites').flush([
      { id: 1, nom: 'Cardiologie' },
      { id: 2, nom: 'Dermatologie' },
    ]);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('affiche la liste des spécialités au démarrage', () => {
    const composant = charger();
    const element = TestBed.createComponent(SpecialitesAdminComponent).nativeElement as HTMLElement;

    expect(composant.liste()).toHaveLength(2);
    expect(composant.liste()[0].nom).toBe('Cardiologie');
    expect(element.textContent).toContain('Spécialités de la clinique');
  });

  it("n'envoie rien tant que le formulaire d'ajout est vide", () => {
    const composant = charger();

    composant.creer();

    expect(composant.formulaire.invalid).toBe(true);
    httpTesting.expectNone('/api/admin/specialites');
  });

  it('crée une spécialité puis recharge la liste', () => {
    const composant = charger();
    composant.formulaire.setValue({ nom: 'Cardiologie' });

    composant.creer();

    const requete = httpTesting.expectOne('/api/admin/specialites');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ nom: 'Cardiologie' });
    requete.flush({ id: 3, nom: 'Cardiologie' });

    // Rechargement après création.
    httpTesting.expectOne('/api/admin/specialites').flush([{ id: 3, nom: 'Cardiologie' }]);
    expect(composant.formulaire.getRawValue().nom).toBe('');
  });

  it('affiche le refus du serveur quand le nom existe déjà (RG-11)', () => {
    const composant = charger();
    composant.formulaire.setValue({ nom: 'Cardiologie' });

    composant.creer();

    httpTesting
      .expectOne('/api/admin/specialites')
      .flush(
        { message: 'Une spécialité existe déjà avec ce nom', code: 'RG-11' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(composant.erreur()).toBe('Une spécialité existe déjà avec ce nom');
    expect(composant.liste()).toHaveLength(2);
  });

  it('renomme une spécialité après activation du mode édition', () => {
    const composant = charger();

    composant.commencerRenommage(composant.liste()[0]);
    expect(composant.enEdition()).toBe(1);
    expect(composant.formulaireRenommage.getRawValue().nom).toBe('Cardiologie');

    composant.formulaireRenommage.setValue({ nom: 'Cardiologie pédiatrique' });
    composant.renommer(composant.liste()[0]);

    const requete = httpTesting.expectOne('/api/admin/specialites/1');
    expect(requete.request.method).toBe('PUT');
    requete.flush({ id: 1, nom: 'Cardiologie pédiatrique' });
    httpTesting
      .expectOne('/api/admin/specialites')
      .flush([{ id: 1, nom: 'Cardiologie pédiatrique' }]);

    expect(composant.enEdition()).toBeNull();
  });

  it('affiche le refus RG-11 quand la suppression est bloquée par un médecin', () => {
    const composant = charger();

    composant.supprimer(composant.liste()[0]);

    httpTesting.expectOne('/api/admin/specialites/1').flush(
      {
        message: 'Cette spécialité est rattachée à 1 médecin(s) : suppression impossible',
        code: 'RG-11',
      },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(composant.erreur()).toContain('RG-11'.replace('RG-11', 'rattachée'));
    // La liste n'a pas bougé : la spécialité est toujours là.
    expect(composant.liste()).toHaveLength(2);
  });
});
