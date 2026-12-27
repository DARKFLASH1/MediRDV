import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MedecinsPage } from './medecins.page';

describe('MedecinsPage', () => {
  let httpTesting: HttpTestingController;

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

  it('liste les médecins avec leur spécialité', async () => {
    const fixture = TestBed.createComponent(MedecinsPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/medecins')
      .flush([{ id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' }]);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Dr Karim Benali');
    expect(element.textContent).toContain('Cardiologie');
    expect(element.querySelector('a')?.getAttribute('href')).toBe('/medecins/10');
  });

  it('affiche un message quand le catalogue est vide', async () => {
    const fixture = TestBed.createComponent(MedecinsPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush([]);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Aucun médecin');
  });

  it("affiche une erreur quand l'API échoue", async () => {
    const fixture = TestBed.createComponent(MedecinsPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush({}, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Impossible de charger');
  });
});
