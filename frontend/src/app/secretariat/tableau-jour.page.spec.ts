import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { TableauJourPage } from './tableau-jour.page';
import { TableauJour } from './secretariat.service';

describe('TableauJourPage', () => {
  let httpTesting: HttpTestingController;

  const MEDECINS = [
    { id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' },
    { id: 11, nom: 'Lefèvre', prenom: 'Élodie', specialite: 'Pédiatrie' },
  ];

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

  const RDV_ANNULE: RendezVous = {
    ...RDV_CONFIRME,
    id: 2,
    medecinId: 11,
    nomMedecin: 'Lefèvre',
    prenomMedecin: 'Élodie',
    specialite: 'Pédiatrie',
    nomPatient: 'Moreau',
    prenomPatient: 'Lucas',
    telephonePatient: '0605060708',
    debut: '2027-01-04T09:00:00Z',
    fin: '2027-01-04T09:30:00Z',
    statut: 'ANNULE',
    motif: 'Vaccination',
  };

  const TABLEAU: TableauJour = {
    fuseau: 'Europe/Paris',
    date: '2027-01-04',
    rendezVous: [RDV_CONFIRME, RDV_ANNULE],
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TableauJourPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  function ouvrir(tableau: TableauJour = TABLEAU) {
    const fixture = TestBed.createComponent(TableauJourPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush(tableau);
    httpTesting.expectOne('/api/medecins').flush(MEDECINS);
    fixture.detectChanges();
    return fixture;
  }

  it('affiche les rendez-vous du jour avec heure locale, patient, médecin et statut (SE1)', () => {
    const fixture = ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Tableau du jour');
    expect(element.textContent).toContain('Lundi 4 janvier 2027');
    expect(element.textContent).toContain('2 rendez-vous');
    expect(element.textContent).toContain('Aïcha Diallo');
    expect(element.textContent).toContain('Dr Karim Benali');
    expect(element.textContent).toContain('Douleur thoracique');
    // 08:00Z = 09:00 à Paris (hiver) : le serveur trie, on affiche en local.
    expect(element.textContent).toContain('09:00 – 09:30');
    expect(element.textContent).toContain('Confirmé');
    expect(element.textContent).toContain('Annulé');
    expect(element.querySelectorAll('tbody tr').length).toBe(2);
  });

  it("affiche un état vide quand aucun rendez-vous n'est prévu", () => {
    const fixture = ouvrir({ ...TABLEAU, rendezVous: [] });
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('0 rendez-vous');
    expect(element.textContent).toContain('Aucun rendez-vous ce jour-là');
    expect(element.querySelector('tbody')).toBeNull();
  });

  it("affiche une erreur quand l'API échoue", () => {
    const fixture = TestBed.createComponent(TableauJourPage);
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/secretariat/rendez-vous')
      .flush({}, { status: 500, statusText: 'Server Error' });
    httpTesting.expectOne('/api/medecins').flush(MEDECINS);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Impossible de charger');
  });

  it('filtre par statut via l’API', () => {
    const fixture = ouvrir();
    fixture.componentInstance.filtres.setValue({ medecinId: '', statut: 'ANNULE' });

    const requete = httpTesting.expectOne(
      (r) => r.url === '/api/secretariat/rendez-vous' && r.params.get('statut') === 'ANNULE',
    );
    requete.flush({ ...TABLEAU, rendezVous: [RDV_ANNULE] });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Lucas Moreau');
    expect(element.textContent).not.toContain('Aïcha Diallo');
  });

  it('filtre par médecin via l’API', () => {
    const fixture = ouvrir();
    const page = fixture.componentInstance;
    page.filtres.setValue({ medecinId: 11, statut: '' });

    const requete = httpTesting.expectOne(
      (r) => r.url === '/api/secretariat/rendez-vous' && r.params.get('medecinId') === '11',
    );
    requete.flush({ ...TABLEAU, rendezVous: [RDV_ANNULE] });
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('tbody tr').length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('Dr Élodie Lefèvre');
  });

  it('liste les médecins du catalogue dans le filtre', () => {
    const fixture = ouvrir();
    const page = fixture.componentInstance;

    expect(page.listeMedecins().length).toBe(2);
    expect(page.listeMedecins()[0].nom).toBe('Benali');
  });

  it('navigue vers le jour suivant puis revient à aujourd’hui', () => {
    const fixture = ouvrir();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('button[aria-label="Jour suivant"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    httpTesting
      .expectOne(
        (r) => r.url === '/api/secretariat/rendez-vous' && r.params.get('date') === '2027-01-05',
      )
      .flush({ ...TABLEAU, date: '2027-01-05', rendezVous: [] });
    fixture.detectChanges();
    expect(element.textContent).toContain('Mardi 5 janvier 2027');

    Array.from(element.querySelectorAll('button'))
      .find((b) => b.textContent?.includes("Aujourd'hui"))!
      .click();
    fixture.detectChanges();
    const retour = httpTesting.expectOne('/api/secretariat/rendez-vous');
    expect(retour.request.params.keys()).toEqual([]);
    retour.flush(TABLEAU);
    fixture.detectChanges();
    expect(element.textContent).toContain('Lundi 4 janvier 2027');
  });
});
