import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { AgendaMedecin } from './agenda-medecin.service';
import { AgendaMedecinPage } from './agenda-medecin.page';

describe('AgendaMedecinPage', () => {
  let httpTesting: HttpTestingController;

  const RDV_CONFIRME: RendezVous = {
    id: 1,
    medecinId: 10,
    nomMedecin: 'Benali',
    prenomMedecin: 'Karim',
    specialite: 'Cardiologie',
    patientId: 5,
    nomPatient: 'Diallo',
    prenomPatient: 'Aïcha',
    telephonePatient: '0601020304',
    debut: '2027-01-04T08:00:00Z',
    fin: '2027-01-04T08:30:00Z',
    statut: 'CONFIRME',
    motif: 'Douleur thoracique',
  };

  const RDV_ARRIVE: RendezVous = {
    ...RDV_CONFIRME,
    id: 2,
    nomPatient: 'Moreau',
    prenomPatient: 'Lucas',
    debut: '2027-01-04T09:00:00Z',
    fin: '2027-01-04T09:30:00Z',
    statut: 'ARRIVE',
    motif: 'Contrôle annuel',
  };

  const AGENDA: AgendaMedecin = {
    fuseau: 'Europe/Paris',
    dateDebut: '2027-01-04',
    dateFin: '2027-01-10',
    vue: 'SEMAINE',
    rendezVous: [RDV_CONFIRME, RDV_ARRIVE],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AgendaMedecinPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  async function ouvrir(agenda: AgendaMedecin = AGENDA) {
    const fixture = TestBed.createComponent(AgendaMedecinPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecin/agenda?vue=SEMAINE').flush(agenda);
    fixture.detectChanges();
    return fixture;
  }

  it('affiche les rendez-vous de la semaine avec patient, heure, motif et statut (M2)', async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Mon agenda');
    expect(element.textContent).toContain('4 – 10 janvier 2027');
    expect(element.textContent).toContain('Aïcha Diallo');
    expect(element.textContent).toContain('Douleur thoracique');
    // 08:00Z = 09:00 à Paris (hiver).
    expect(element.textContent).toContain('09:00');
    expect(element.querySelectorAll('.bloc').length).toBe(2);
    expect(element.textContent).toContain('Confirmé');
    // Le bloc du rendez-vous confirmé et celui du rendez-vous arrivé.
    expect(element.querySelector('.bloc.statut-confirme')).toBeTruthy();
    expect(element.querySelector('.bloc.statut-arrive')).toBeTruthy();
  });

  it('affiche un état vide quand aucun rendez-vous actif ne couvre la période', async () => {
    const fixture = await ouvrir({ ...AGENDA, rendezVous: [] });
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Aucun rendez-vous actif');
    expect(element.querySelectorAll('.bloc').length).toBe(0);
  });

  it('ouvre le panneau de détail au clic avec téléphone, motif complet et statut (M2)', async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.bloc.statut-arrive') as HTMLButtonElement).click();
    fixture.detectChanges();

    const panneau = element.querySelector('.panneau') as HTMLElement;
    expect(panneau).toBeTruthy();
    expect(panneau.textContent).toContain('Lucas Moreau');
    expect(panneau.textContent).toContain('0601020304');
    expect(panneau.textContent).toContain('Contrôle annuel');
    expect(panneau.textContent).toContain('Arrivé');
    expect(panneau.textContent).toContain('10:00'); // 09:00Z = 10:00 Paris
    // M3 : sur un rendez-vous ARRIVE, le panneau propose « Terminé »
    // en plus du bouton Fermer.
    expect(panneau.querySelectorAll('button').length).toBe(2);
    expect(panneau.textContent).toContain('Terminé');
  });

  it("masque le bouton « Terminé » sur un rendez-vous qui n'est pas ARRIVE (M3)", async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.bloc.statut-confirme') as HTMLButtonElement).click();
    fixture.detectChanges();

    const panneau = element.querySelector('.panneau') as HTMLElement;
    expect(panneau.textContent).toContain('Aïcha Diallo');
    expect(panneau.querySelectorAll('button').length).toBe(1); // Fermer seulement
    expect(panneau.textContent).not.toContain('Terminé');
  });

  it("clôture un rendez-vous ARRIVE puis recharge l'agenda (M3)", async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.bloc.statut-arrive') as HTMLButtonElement).click();
    fixture.detectChanges();

    const boutonTerminer = Array.from(
      (element.querySelector('.panneau') as HTMLElement).querySelectorAll('button'),
    ).find((b) => b.textContent?.includes('Terminé')) as HTMLButtonElement;
    boutonTerminer.click();
    fixture.detectChanges();

    // POST de clôture, puis rechargement de la période affichée.
    httpTesting
      .expectOne('/api/medecin/rendez-vous/2/terminer')
      .flush({ ...RDV_ARRIVE, statut: 'TERMINE' });
    httpTesting
      .expectOne('/api/medecin/agenda?date=2027-01-04&vue=SEMAINE')
      .flush({ ...AGENDA, rendezVous: [RDV_CONFIRME] });
    fixture.detectChanges();

    // Le rendez-vous terminé n'est plus actif : plus de panneau, un seul bloc.
    expect(element.querySelector('.panneau')).toBeNull();
    expect(element.querySelectorAll('.bloc').length).toBe(1);
    expect(element.textContent).not.toContain('Lucas Moreau');
  });

  it('affiche le message du serveur si la clôture est refusée (M3, RG-04)', async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.bloc.statut-arrive') as HTMLButtonElement).click();
    fixture.detectChanges();

    const boutonTerminer = Array.from(
      (element.querySelector('.panneau') as HTMLElement).querySelectorAll('button'),
    ).find((b) => b.textContent?.includes('Terminé')) as HTMLButtonElement;
    boutonTerminer.click();
    fixture.detectChanges();

    httpTesting
      .expectOne('/api/medecin/rendez-vous/2/terminer')
      .flush(
        { message: 'Seul un rendez-vous ARRIVE peut être terminé (statut actuel : CONFIRME)' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    const panneau = element.querySelector('.panneau') as HTMLElement;
    expect(panneau.textContent).toContain('Seul un rendez-vous ARRIVE peut être terminé');
    // Pas de rechargement en cas de refus : le panneau reste ouvert.
    httpTesting.expectNone('/api/medecin/agenda?date=2027-01-04&vue=SEMAINE');
  });

  it('bascule en vue Jour et navigue dans les jours avec les appels attendus', async () => {
    const fixture = await ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    const boutonJour = Array.from(element.querySelectorAll('mat-button-toggle button')).find((b) =>
      b.textContent?.includes('Jour'),
    ) as HTMLButtonElement;
    boutonJour.click();
    fixture.detectChanges();

    const requeteJour = httpTesting.expectOne('/api/medecin/agenda?date=2027-01-04&vue=JOUR');
    requeteJour.flush({ ...AGENDA, dateFin: '2027-01-04', vue: 'JOUR' });
    fixture.detectChanges();
    expect(element.textContent).toContain('Lundi 4 janvier 2027');

    const suivant = element.querySelector(
      'button[aria-label="Période suivante"]',
    ) as HTMLButtonElement;
    suivant.click();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/medecin/agenda?date=2027-01-05&vue=JOUR')
      .flush({ ...AGENDA, dateDebut: '2027-01-05', dateFin: '2027-01-05', vue: 'JOUR' });
    fixture.detectChanges();
    expect(element.textContent).toContain('Mardi 5 janvier 2027');

    const precedent = element.querySelector(
      'button[aria-label="Période précédente"]',
    ) as HTMLButtonElement;
    precedent.click();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/medecin/agenda?date=2027-01-04&vue=JOUR')
      .flush({ ...AGENDA, dateFin: '2027-01-04', vue: 'JOUR' });
    fixture.detectChanges();

    const aujourdhui = Array.from(element.querySelectorAll('button')).find((b) =>
      b.textContent?.includes("Aujourd'hui"),
    ) as HTMLButtonElement;
    aujourdhui.click();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecin/agenda?vue=JOUR').flush({
      ...AGENDA,
      dateDebut: '2027-01-06',
      dateFin: '2027-01-06',
      vue: 'JOUR',
    });
    fixture.detectChanges();
  });

  it('affiche un message si le chargement échoue', async () => {
    const fixture = TestBed.createComponent(AgendaMedecinPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/medecin/agenda?vue=SEMAINE')
      .flush({ message: 'Erreur' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      "Impossible de charger l'agenda",
    );
  });
});
