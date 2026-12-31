import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ANIMATION_MODULE_TYPE } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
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

  const RDV_RESERVE: RendezVous = {
    ...RDV_CONFIRME,
    id: 3,
    statut: 'RESERVE',
    motif: 'Douleur abdominale',
  };

  const RDV_ARRIVE: RendezVous = {
    ...RDV_CONFIRME,
    id: 4,
    statut: 'ARRIVE',
  };

  const RDV_TERMINE: RendezVous = {
    ...RDV_CONFIRME,
    id: 5,
    statut: 'TERMINE',
  };

  const TABLEAU: TableauJour = {
    fuseau: 'Europe/Paris',
    date: '2027-01-04',
    rendezVous: [RDV_CONFIRME, RDV_ANNULE],
  };

  /** Date du jour dans le fuseau de la clinique (RG-07). */
  function dateAujourdhui(): string {
    return new Intl.DateTimeFormat('en-CA', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      timeZone: 'Europe/Paris',
    }).format(new Date());
  }

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TableauJourPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        // Fermeture des dialogues sans animation (microtâches) dans les tests.
        { provide: ANIMATION_MODULE_TYPE, useValue: 'NoopAnimations' },
      ],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    TestBed.inject(MatDialog).closeAll();
    httpTesting.verify();
  });

  /** Laisse la fermeture du dialogue MatDialog (microtâches) se terminer. */
  async function apresFermetureDialogue(fixture: { detectChanges(): void }) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
  }

  function boutonTexte(racine: ParentNode, texte: string): HTMLButtonElement {
    const bouton = Array.from(racine.querySelectorAll('button')).find((b) =>
      b.textContent?.includes(texte),
    ) as HTMLButtonElement | undefined;
    expect(bouton).toBeTruthy();
    return bouton as HTMLButtonElement;
  }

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

  function bouton(
    fixture: ReturnType<typeof TestBed.createComponent<TableauJourPage>>,
    libelle: string,
  ) {
    const element = fixture.nativeElement as HTMLElement;
    return Array.from(element.querySelectorAll('button')).find((b) =>
      b.textContent?.includes(libelle),
    ) as HTMLButtonElement;
  }

  function boutonArrive(fixture: ReturnType<typeof TestBed.createComponent<TableauJourPage>>) {
    return bouton(fixture, 'Arrivé');
  }

  function boutonAbsent(fixture: ReturnType<typeof TestBed.createComponent<TableauJourPage>>) {
    return bouton(fixture, 'Absent');
  }

  /** Rendez-vous dont l'heure de début est dépassée ({@code ecart} ms avant maintenant). */
  function rdvPasse(ecart: number): RendezVous {
    return {
      ...RDV_RESERVE,
      debut: new Date(Date.now() - ecart).toISOString(),
      fin: new Date(Date.now() - ecart + 30 * 60 * 1000).toISOString(),
    };
  }

  it('propose « Arrivé » seulement sur un rendez-vous Réservé ou Confirmé (SE2, RG-04)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [RDV_RESERVE, RDV_ANNULE],
    });
    const element = fixture.nativeElement as HTMLElement;

    expect(boutonArrive(fixture)).toBeTruthy();
    expect(boutonArrive(fixture).disabled).toBe(false);
    // La ligne annulée n'a aucun bouton d'action.
    const lignes = element.querySelectorAll('tbody tr');
    expect(lignes[1].textContent).not.toContain('Arrivé');
  });

  it('désactive le bouton quand la journée affichée n’est pas celle du rendez-vous (RG-07)', () => {
    const fixture = ouvrir({ ...TABLEAU, date: '2020-01-06' });

    expect(boutonArrive(fixture)).toBeTruthy();
    expect(boutonArrive(fixture).disabled).toBe(true);
  });

  it('marque un patient comme arrivé puis recharge le tableau (SE2, RG-16)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    boutonArrive(fixture).click();
    fixture.detectChanges();

    httpTesting
      .expectOne('/api/secretariat/rendez-vous/3/arrivee')
      .flush({ ...RDV_RESERVE, statut: 'ARRIVE' });
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE, statut: 'ARRIVE' }],
    });
    fixture.detectChanges();

    expect(element.querySelectorAll('.badge.statut-arrive').length).toBe(1);
    expect(element.textContent).not.toContain('Impossible');
  });

  it('propose « Absent » avec « Arrivé » et l’active une fois l’heure de début passée (SE3, RG-07)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [rdvPasse(60 * 60 * 1000)],
    });

    expect(boutonArrive(fixture)).toBeTruthy();
    expect(boutonAbsent(fixture)).toBeTruthy();
    expect(boutonAbsent(fixture).disabled).toBe(false);
  });

  it('désactive « Absent » tant que l’heure de début n’est pas atteinte (SE3, RG-07)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [rdvPasse(-60 * 60 * 1000)],
    });

    expect(boutonAbsent(fixture)).toBeTruthy();
    expect(boutonAbsent(fixture).disabled).toBe(true);
    expect(boutonAbsent(fixture).title).toContain("après l'heure de début");
  });

  it('marque un patient comme absent puis recharge le tableau (SE3, RG-16)', () => {
    const passe = rdvPasse(60 * 60 * 1000);
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [passe],
    });
    const element = fixture.nativeElement as HTMLElement;

    boutonAbsent(fixture).click();
    fixture.detectChanges();

    httpTesting.expectOne('/api/secretariat/rendez-vous/3/absence').flush({
      ...passe,
      statut: 'ABSENT',
    });
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...passe, statut: 'ABSENT' }],
    });
    fixture.detectChanges();

    expect(element.querySelectorAll('.badge.statut-absent').length).toBe(1);
    expect(element.textContent).not.toContain('Impossible');
  });

  it('affiche le refus du serveur pour une absence (RG-07)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [rdvPasse(60 * 60 * 1000)],
    });
    const element = fixture.nativeElement as HTMLElement;

    boutonAbsent(fixture).click();
    fixture.detectChanges();

    httpTesting
      .expectOne('/api/secretariat/rendez-vous/3/absence')
      .flush(
        { message: "L'absence ne peut être marquée qu'après l'heure de début du rendez-vous" },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    expect(element.textContent).toContain(
      "L'absence ne peut être marquée qu'après l'heure de début du rendez-vous",
    );
    // Aucun rechargement en cas de refus : la ligne reste Réservé.
    httpTesting.expectNone((r) => r.url === '/api/secretariat/rendez-vous');
    expect(element.querySelectorAll('.badge.statut-reserve').length).toBe(1);
  });

  it('propose les actions SE4 selon le statut : Confirmer, Terminer, Annuler (RG-04)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [RDV_RESERVE, RDV_CONFIRME, RDV_ARRIVE, RDV_TERMINE],
    });
    const lignes = (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');

    // RESERVE : les deux actions de marquage plus confirmation et annulation.
    expect(lignes[0].textContent).toContain('Arrivé');
    expect(lignes[0].textContent).toContain('Confirmer');
    expect(lignes[0].textContent).toContain('Annuler');
    // CONFIRME : déjà confirmé, pas de bouton « Confirmer ».
    expect(lignes[1].textContent).toContain('Annuler');
    expect(lignes[1].textContent).not.toContain('Confirmer');
    // ARRIVE : seule la clôture reste possible (le badge lui-même dit « Arrivé »).
    expect(lignes[2].textContent).not.toContain('Annuler');
    expect(lignes[2].textContent).not.toContain('Absent');
    const boutonsArrive = lignes[2].querySelectorAll('button');
    expect(boutonsArrive.length).toBe(1);
    expect(boutonsArrive[0].textContent).toContain('Terminer');
    // TERMINE : état final, aucune action.
    expect(lignes[3].querySelectorAll('button').length).toBe(0);
  });

  it('confirme un rendez-vous réservé puis recharge le tableau (SE4, RG-16)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    bouton(fixture, 'Confirmer').click();
    fixture.detectChanges();

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/3/statut');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ statut: 'CONFIRME' });
    requete.flush({ ...RDV_RESERVE, statut: 'CONFIRME' });
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE, statut: 'CONFIRME' }],
    });
    fixture.detectChanges();

    expect(element.querySelectorAll('.badge.statut-confirme').length).toBe(1);
    expect(element.textContent).not.toContain('Impossible');
  });

  it('termine un rendez-vous arrivé puis recharge le tableau (SE4, RG-16)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_ARRIVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    bouton(fixture, 'Terminer').click();
    fixture.detectChanges();

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/4/statut');
    expect(requete.request.body).toEqual({ statut: 'TERMINE' });
    requete.flush({ ...RDV_ARRIVE, statut: 'TERMINE' });
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_ARRIVE, statut: 'TERMINE' }],
    });
    fixture.detectChanges();

    expect(element.querySelectorAll('.badge.statut-termine').length).toBe(1);
  });

  it('annule un rendez-vous après confirmation du dialogue puis recharge (SE4, RG-16)', async () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    bouton(fixture, 'Annuler').click();
    fixture.detectChanges();

    expect(document.body.textContent).toContain('Annuler ce rendez-vous ?');
    expect(document.body.textContent).toContain('Garder le rendez-vous');
    boutonTexte(document.body, 'Oui, annuler').click();
    await apresFermetureDialogue(fixture);

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/3/statut');
    expect(requete.request.body).toEqual({ statut: 'ANNULE' });
    requete.flush({ ...RDV_RESERVE, statut: 'ANNULE' });
    httpTesting.expectOne('/api/secretariat/rendez-vous').flush({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE, statut: 'ANNULE' }],
    });
    fixture.detectChanges();

    expect(element.querySelectorAll('.badge.statut-annule').length).toBe(1);
  });

  it('ne fait rien quand l’annulation est refusée dans le dialogue (SE4)', async () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });

    bouton(fixture, 'Annuler').click();
    fixture.detectChanges();

    boutonTexte(document.body, 'Garder le rendez-vous').click();
    await apresFermetureDialogue(fixture);

    // Aucun appel serveur : le rendez-vous reste réservé.
    httpTesting.expectNone(
      (r) =>
        r.url === '/api/secretariat/rendez-vous/3/statut' ||
        r.url === '/api/secretariat/rendez-vous',
    );
    expect(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.badge.statut-reserve').length,
    ).toBe(1);
  });

  it('affiche le refus du serveur pour une transition interdite sans recharger (SE4, RG-04)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    bouton(fixture, 'Confirmer').click();
    fixture.detectChanges();

    httpTesting.expectOne('/api/secretariat/rendez-vous/3/statut').flush(
      {
        message:
          'Transition interdite : RESERVE → TERMINE. Depuis RESERVE, les statuts autorisés sont : CONFIRME, ARRIVE, ANNULE, ABSENT',
      },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(element.textContent).toContain('Transition interdite : RESERVE → TERMINE');
    httpTesting.expectNone((r) => r.url === '/api/secretariat/rendez-vous');
    expect(element.querySelectorAll('.badge.statut-reserve').length).toBe(1);
  });

  it('affiche le refus du serveur sans modifier la ligne (RG-04 / RG-07)', () => {
    const fixture = ouvrir({
      ...TABLEAU,
      date: dateAujourdhui(),
      rendezVous: [{ ...RDV_RESERVE }],
    });
    const element = fixture.nativeElement as HTMLElement;

    boutonArrive(fixture).click();
    fixture.detectChanges();

    httpTesting
      .expectOne('/api/secretariat/rendez-vous/3/arrivee')
      .flush(
        { message: "L'arrivée ne peut être marquée que le jour du rendez-vous" },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    expect(element.textContent).toContain(
      "L'arrivée ne peut être marquée que le jour du rendez-vous",
    );
    // Aucun rechargement en cas de refus : la ligne reste Réservé.
    httpTesting.expectNone((r) => r.url === '/api/secretariat/rendez-vous');
    expect(element.querySelectorAll('.badge.statut-reserve').length).toBe(1);
  });
});
