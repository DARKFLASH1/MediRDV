import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MedecinsPage } from './medecins.page';

describe('MedecinsPage', () => {
  let httpTesting: HttpTestingController;

  const MEDECINS = [
    { id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' },
    { id: 11, nom: 'Lefèvre', prenom: 'Élodie', specialite: 'Pédiatrie' },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MedecinsPage],
      // RouterLink (« Voir les créneaux ») exige le routeur.
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  function charger(): {
    fixture: ReturnType<typeof TestBed.createComponent<MedecinsPage>>;
    composant: MedecinsPage;
  } {
    const fixture = TestBed.createComponent(MedecinsPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush(MEDECINS);
    fixture.detectChanges();
    return { fixture, composant: fixture.componentInstance };
  }

  it('liste les médecins avec leur spécialité', async () => {
    const { fixture } = charger();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Dr Karim Benali');
    expect(element.textContent).toContain('Cardiologie');
    expect(element.querySelector('a')?.getAttribute('href')).toBe('/medecins/10');
  });

  it('alimente la liste des spécialités à partir du catalogue', () => {
    const { composant } = charger();

    expect(composant.specialites()).toEqual(['Cardiologie', 'Pédiatrie']);
  });

  it('filtre par spécialité et par nom via l’API (P2)', () => {
    const { composant } = charger();
    composant.filtres.setValue({ nom: ' lefevre ', specialite: 'Pédiatrie' });

    composant.rechercher();

    const requete = httpTesting.expectOne(
      (r) =>
        r.url === '/api/medecins' &&
        r.params.get('specialite') === 'Pédiatrie' &&
        r.params.get('nom') === 'lefevre',
    );
    requete.flush([MEDECINS[1]]);

    expect(composant.liste()).toHaveLength(1);
    expect(composant.liste()[0].nom).toBe('Lefèvre');
  });

  it('affiche « Aucun résultat » quand la recherche ne correspond à rien', () => {
    const { fixture, composant } = charger();
    composant.filtres.setValue({ nom: 'personne', specialite: '' });

    composant.rechercher();

    httpTesting.expectOne((r) => r.url === '/api/medecins').flush([]);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Aucun résultat');
  });

  it('efface les filtres et recharge le catalogue complet', () => {
    const { composant } = charger();
    composant.filtres.setValue({ nom: 'personne', specialite: 'Pédiatrie' });
    composant.rechercher();
    httpTesting.expectOne((r) => r.url === '/api/medecins').flush([]);

    composant.effacerFiltres();

    expect(composant.filtres.getRawValue()).toEqual({ nom: '', specialite: '' });
    const rechargement = httpTesting.expectOne((r) => r.url === '/api/medecins');
    expect(rechargement.request.params.keys()).toEqual([]);
    rechargement.flush(MEDECINS);
    expect(composant.liste()).toHaveLength(2);
  });

  it('affiche un message quand le catalogue est vide', () => {
    const fixture = TestBed.createComponent(MedecinsPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush([]);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Aucun médecin');
  });

  it("affiche une erreur quand l'API échoue", () => {
    const fixture = TestBed.createComponent(MedecinsPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush({}, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Impossible de charger');
  });
});
