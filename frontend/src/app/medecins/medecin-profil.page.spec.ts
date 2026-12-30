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

  const RDV = {
    id: 99,
    medecinId: 10,
    nomMedecin: 'Benali',
    prenomMedecin: 'Karim',
    specialite: 'Cardiologie',
    patientId: 5,
    nomPatient: 'Martin',
    prenomPatient: 'Claire',
    debut: '2027-01-04T08:00:00Z',
    fin: '2027-01-04T08:30:00Z',
    statut: 'RESERVE',
    motif: 'Consultation de contrôle',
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

  function cliquerCreneau(
    fixture: ReturnType<typeof TestBed.createComponent<MedecinProfilPage>>,
    heure: string,
  ) {
    const element = fixture.nativeElement as HTMLElement;
    const bouton = Array.from(element.querySelectorAll('button.creneau')).find((b) =>
      b.textContent?.includes(heure),
    ) as HTMLButtonElement;
    expect(bouton).toBeTruthy();
    bouton.click();
    fixture.detectChanges();
  }

  function soumettre(fixture: ReturnType<typeof TestBed.createComponent<MedecinProfilPage>>) {
    const element = fixture.nativeElement as HTMLElement;
    const formulaire = element.querySelector('form') as HTMLFormElement;
    expect(formulaire).toBeTruthy();
    formulaire.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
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

  it('ouvre le formulaire de réservation quand on sélectionne un créneau (P4)', async () => {
    const fixture = await page();

    cliquerCreneau(fixture, '09:00');

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Réserver le Lundi 4 janvier à 09:00');
    expect(element.querySelector('textarea[formControlName="motif"]')).toBeTruthy();
  });

  it('refuse un motif vide sans appeler lAPI (RG-14)', async () => {
    const fixture = await page();
    cliquerCreneau(fixture, '09:00');

    soumettre(fixture);

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Le motif de consultation est obligatoire');
    // Aucune requête POST n'est partie.
    httpTesting.expectNone('/api/rendez-vous');
  });

  it('réserve le créneau choisi et affine le créneau (P4, RG-16)', async () => {
    const fixture = await page();
    cliquerCreneau(fixture, '09:00');
    const composant = fixture.componentInstance;
    composant.formulaire.setValue({ motif: '  Consultation de contrôle  ' });

    soumettre(fixture);

    const requete = httpTesting.expectOne('/api/rendez-vous');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      medecinId: 10,
      debut: '2027-01-04T08:00:00Z',
      motif: 'Consultation de contrôle',
    });
    requete.flush(RDV);

    // Le serveur confirme : message de succès et rechargement des créneaux,
    // le créneau réservé n'y figure plus (RG-05).
    fixture.detectChanges();
    const rechargement = httpTesting.expectOne('/api/medecins/10/creneaux');
    rechargement.flush({
      ...PROFIL,
      jours: [
        {
          date: '2027-01-04',
          creneaux: [{ debut: '2027-01-04T08:30:00Z', fin: '2027-01-04T09:00:00Z' }],
        },
      ],
    });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Rendez-vous réservé');
    expect(element.textContent).toContain('Statut : RESERVE');
    expect(element.textContent).toContain('Consultation de contrôle');
    expect(element.querySelector('textarea[formControlName="motif"]')).toBeNull();
    expect(element.textContent).toContain('09:30');
    const creneauxRestants = Array.from(element.querySelectorAll('button.creneau'));
    expect(creneauxRestants.some((b) => b.textContent?.includes('09:00'))).toBe(false);
  });

  it('invite à choisir un autre créneau quand le créneau est déjà pris (RG-01)', async () => {
    const fixture = await page();
    cliquerCreneau(fixture, '09:00');
    fixture.componentInstance.formulaire.setValue({ motif: 'Contrôle' });

    soumettre(fixture);

    httpTesting.expectOne('/api/rendez-vous').flush(
      {
        message: "Ce créneau n'est plus disponible : choisissez-en un autre",
        code: 'RG-01',
      },
      { status: 409, statusText: 'Conflict' },
    );
    fixture.detectChanges();
    // Le formulaire se ferme et les créneaux sont rechargés.
    const rechargement = httpTesting.expectOne('/api/medecins/10/creneaux');
    rechargement.flush(PROFIL);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain("n'est plus disponible");
    expect(element.querySelector('textarea[formControlName="motif"]')).toBeNull();
  });

  it('affiche le message derreur du serveur en cas de refus métier (RG-15)', async () => {
    const fixture = await page();
    cliquerCreneau(fixture, '09:00');
    fixture.componentInstance.formulaire.setValue({ motif: 'Contrôle' });

    soumettre(fixture);

    httpTesting
      .expectOne('/api/rendez-vous')
      .flush(
        { message: 'Ce créneau est déjà passé', code: 'RG-15' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Ce créneau est déjà passé');
    // Le formulaire reste ouvert pour corriger ou choisir ailleurs.
    expect(element.querySelector('textarea[formControlName="motif"]')).toBeTruthy();
  });
});
