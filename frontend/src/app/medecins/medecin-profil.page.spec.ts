import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { MedecinProfilPage } from './medecin-profil.page';

describe('MedecinProfilPage', () => {
  let httpTesting: HttpTestingController;

  /** Réponse du serveur : instants UTC + fuseau (RG-13), 08:00Z = 09:00 à Paris. */
  const PROFIL = {
    medecinId: 10,
    nom: 'Benali',
    prenom: 'Karim',
    specialite: 'Cardiologie',
    dureeConsultationMinutes: 30,
    fuseau: 'Europe/Paris',
    jours: [
      {
        date: '2027-01-04',
        creneaux: [
          { debut: '2027-01-04T08:00:00Z', fin: '2027-01-04T08:30:00Z' },
          { debut: '2027-01-04T08:30:00Z', fin: '2027-01-04T09:00:00Z' },
        ],
      },
    ],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MedecinProfilPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        // La page lit l'identifiant dans la route (/medecins/:id).
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: '10' }) } },
        },
      ],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  async function page() {
    const fixture = TestBed.createComponent(MedecinProfilPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(PROFIL);
    fixture.detectChanges();
    return fixture;
  }

  it('affiche le profil et les créneaux en heure locale (RG-13)', async () => {
    const fixture = await page();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Dr Karim Benali');
    expect(element.textContent).toContain('Cardiologie');
    expect(element.textContent).toContain('Consultation 30 min');
    // Jour local regroupé (P3) : lundi 4 janvier 2027.
    expect(element.textContent).toContain('Lundi 4 janvier');
    // 08:00Z et 08:30Z affichés en Europe/Paris : 09:00 et 09:30.
    expect(element.textContent).toContain('09:00');
    expect(element.textContent).toContain('09:30');
    expect(element.textContent).toContain('Europe/Paris');
  });

  it('affiche « aucun créneau » quand le médecin nen a aucun', async () => {
    const fixture = TestBed.createComponent(MedecinProfilPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins/10/creneaux').flush({ ...PROFIL, jours: [] });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Aucun créneau disponible');
  });

  it('affiche lintrouvable renvoyé par le serveur (404)', async () => {
    const fixture = TestBed.createComponent(MedecinProfilPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/medecins/10/creneaux')
      .flush({ message: 'Médecin introuvable' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Médecin introuvable');
  });
});
