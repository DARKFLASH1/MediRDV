import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ANIMATION_MODULE_TYPE } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { provideRouter } from '@angular/router';
import { RendezVous } from './rendez-vous.service';
import { MesRendezVousPage } from './mes-rendez-vous.page';

describe('MesRendezVousPage', () => {
  let httpTesting: HttpTestingController;

  /** Heure fixe de test : lundi 4 janvier 2027, 07:00 UTC (08:00 à Paris). */
  const MAINTENANT = new Date('2027-01-04T07:00:00Z').getTime();

  const RDV_TARD: RendezVous = {
    id: 1,
    medecinId: 10,
    nomMedecin: 'Benali',
    prenomMedecin: 'Karim',
    specialite: 'Cardiologie',
    patientId: 5,
    nomPatient: 'Martin',
    prenomPatient: 'Claire',
    debut: '2027-01-04T10:00:00Z',
    fin: '2027-01-04T10:30:00Z',
    statut: 'RESERVE',
    motif: 'Consultation de contrôle',
  };

  const RDV_PROCHE: RendezVous = {
    ...RDV_TARD,
    id: 2,
    debut: '2027-01-04T08:30:00Z',
    fin: '2027-01-04T09:00:00Z',
    motif: 'Renouvellement d’ordonnance',
  };

  const RDV_PASSE: RendezVous = {
    ...RDV_TARD,
    id: 3,
    debut: '2027-01-02T09:00:00Z',
    fin: '2027-01-02T09:30:00Z',
    statut: 'TERMINE',
    motif: 'Bilan annuel',
  };

  const LISTE = {
    fuseau: 'Europe/Paris',
    aVenir: [RDV_TARD, RDV_PROCHE],
    passes: [RDV_PASSE],
  };

  beforeEach(async () => {
    vi.spyOn(Date, 'now').mockReturnValue(MAINTENANT);
    await TestBed.configureTestingModule({
      imports: [MesRendezVousPage],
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
    vi.restoreAllMocks();
    httpTesting.verify();
  });

  async function ouvrirPage(liste = LISTE) {
    const fixture = TestBed.createComponent(MesRendezVousPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/rendez-vous').flush(liste);
    fixture.detectChanges();
    return fixture;
  }

  function carte(element: HTMLElement, texte: string): HTMLElement {
    const cartes = Array.from(element.querySelectorAll('mat-card.rendez-vous'));
    const trouvee = cartes.find((c) => c.textContent?.includes(texte));
    expect(trouvee).toBeTruthy();
    return trouvee as HTMLElement;
  }

  function boutonTexte(racine: ParentNode, texte: string): HTMLButtonElement {
    const bouton = Array.from(racine.querySelectorAll('button')).find((b) =>
      b.textContent?.includes(texte),
    ) as HTMLButtonElement | undefined;
    expect(bouton).toBeTruthy();
    return bouton as HTMLButtonElement;
  }

  /** Laisse la fermeture du dialogue MatDialog (microtâches) se terminer. */
  async function apresFermetureDialogue(fixture: { detectChanges(): void }) {
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
  }

  it('affiche les rendez-vous à venir en heure locale avec médecin, spécialité, motif et statut (P7)', async () => {
    const fixture = await ouvrirPage();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Mes rendez-vous');
    expect(element.textContent).toContain('À venir (2)');
    expect(element.textContent).toContain('Passés (1)');
    // 10:00Z = 11:00 à Paris, date complète en français.
    expect(element.textContent).toContain('11:00 – 11:30');
    expect(element.textContent).toContain('Dr Karim Benali');
    expect(element.textContent).toContain('Cardiologie');
    expect(element.textContent).toContain('Lundi 4 janvier 2027');
    expect(element.textContent).toContain('Consultation de contrôle');
    expect(element.textContent).toContain('Réservé');
  });

  it('affiche la section des rendez-vous passés avec leur statut (P7)', async () => {
    const fixture = await ouvrirPage();
    const element = fixture.nativeElement as HTMLElement;

    const onglets = element.querySelectorAll('.mat-mdc-tab');
    expect(onglets.length).toBe(2);
    (onglets[1] as HTMLElement).click();
    fixture.detectChanges();

    expect(element.textContent).toContain('Bilan annuel');
    expect(element.textContent).toContain('Terminé');
    expect(element.textContent).toContain('Samedi 2 janvier 2027');
    // Un rendez-vous passé n'a pas de boutons Annuler / Reporter.
    const cartePassee = carte(element, 'Bilan annuel');
    expect(cartePassee.querySelectorAll('button').length).toBe(0);
  });

  it('désactive Annuler et Reporter à moins de 2 h du début et laisse actifs au-delà (RG-02)', async () => {
    const fixture = await ouvrirPage();
    const element = fixture.nativeElement as HTMLElement;

    const proche = carte(element, 'Renouvellement');
    expect(boutonTexte(proche, 'Annuler').disabled).toBe(true);
    expect(boutonTexte(proche, 'Reporter').disabled).toBe(true);
    expect(proche.textContent).toContain(
      'Annulation et report impossibles moins de 2 h avant le rendez-vous.',
    );

    const tard = carte(element, 'Consultation de contrôle');
    expect(boutonTexte(tard, 'Annuler').disabled).toBe(false);
    expect(boutonTexte(tard, 'Reporter').disabled).toBe(false);
    expect(tard.textContent).not.toContain('impossibles moins de 2 h');
  });

  it('autorise Annuler à exactement 2 h du début (RG-02)', async () => {
    const aDeuxHeures: RendezVous = {
      ...RDV_TARD,
      debut: '2027-01-04T09:00:00Z',
      fin: '2027-01-04T09:30:00Z',
    };
    const fixture = await ouvrirPage({ ...LISTE, aVenir: [aDeuxHeures] });
    const element = fixture.nativeElement as HTMLElement;

    expect(boutonTexte(carte(element, 'Consultation de contrôle'), 'Annuler').disabled).toBe(false);
  });

  it('affiche les états vides quand le patient n’a aucun rendez-vous', async () => {
    const fixture = await ouvrirPage({ fuseau: 'Europe/Paris', aVenir: [], passes: [] });
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('À venir (0)');
    expect(element.textContent).toContain("Vous n'avez aucun rendez-vous à venir.");
    expect(element.textContent).toContain('Trouver un médecin');
  });

  it('affiche un message si le chargement échoue', async () => {
    const fixture = TestBed.createComponent(MesRendezVousPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting
      .expectOne('/api/rendez-vous')
      .flush({ message: 'Erreur' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Impossible de charger vos rendez-vous');
  });

  it('annule un rendez-vous après confirmation puis recharge la liste (P5, RG-16)', async () => {
    const fixture = await ouvrirPage();
    const element = fixture.nativeElement as HTMLElement;

    boutonTexte(carte(element, 'Consultation de contrôle'), 'Annuler').click();
    fixture.detectChanges();

    expect(document.body.textContent).toContain('Annuler ce rendez-vous ?');
    expect(document.body.textContent).toContain('Garder le rendez-vous');
    boutonTexte(document.body, 'Oui, annuler').click();
    await apresFermetureDialogue(fixture);

    const requete = httpTesting.expectOne('/api/rendez-vous/1');
    expect(requete.request.method).toBe('DELETE');
    requete.flush({ ...RDV_TARD, statut: 'ANNULE' });

    // Rechargement de la liste après l'annulation.
    httpTesting.expectOne('/api/rendez-vous').flush({
      fuseau: 'Europe/Paris',
      aVenir: [RDV_PROCHE],
      passes: [{ ...RDV_TARD, statut: 'ANNULE' }, RDV_PASSE],
    });
    fixture.detectChanges();

    expect(element.textContent).toContain('Rendez-vous annulé');
    expect(element.textContent).toContain('Passés (2)');
    // Le rendez-vous annulé figure désormais dans les passés.
    const onglets = element.querySelectorAll('.mat-mdc-tab');
    (onglets[1] as HTMLElement).click();
    fixture.detectChanges();
    expect(element.textContent).toContain('Annulé');
  });

  it('ouvre le dialogue de report, choisit un nouveau créneau et crée le nouveau rendez-vous (P6, RG-06)', async () => {
    const fixture = await ouvrirPage();
    const element = fixture.nativeElement as HTMLElement;

    boutonTexte(carte(element, 'Consultation de contrôle'), 'Reporter').click();
    fixture.detectChanges();

    const creneaux = httpTesting.expectOne('/api/medecins/10/creneaux');
    expect(creneaux.request.method).toBe('GET');
    creneaux.flush({
      medecinId: 10,
      nom: 'Benali',
      prenom: 'Karim',
      specialite: 'Cardiologie',
      dureeConsultationMinutes: 30,
      fuseau: 'Europe/Paris',
      jours: [
        {
          date: '2027-01-05',
          creneaux: [
            { debut: '2027-01-05T08:00:00Z', fin: '2027-01-05T08:30:00Z' },
            { debut: '2027-01-05T08:30:00Z', fin: '2027-01-05T09:00:00Z' },
          ],
        },
      ],
    });
    fixture.detectChanges();

    expect(document.body.textContent).toContain('Reporter ce rendez-vous');
    boutonTexte(document.body, '09:00').click();
    fixture.detectChanges();
    boutonTexte(document.body, 'Confirmer le report').click();
    fixture.detectChanges();

    const requete = httpTesting.expectOne('/api/rendez-vous/1/report');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      medecinId: 10,
      debut: '2027-01-05T08:00:00Z',
    });
    requete.flush({
      ...RDV_TARD,
      id: 42,
      debut: '2027-01-05T08:00:00Z',
      fin: '2027-01-05T08:30:00Z',
    });
    await apresFermetureDialogue(fixture);

    httpTesting.expectOne('/api/rendez-vous').flush({
      fuseau: 'Europe/Paris',
      aVenir: [{ ...RDV_TARD, id: 42, debut: '2027-01-05T08:00:00Z' }],
      passes: [RDV_TARD, RDV_PROCHE, RDV_PASSE],
    });
    fixture.detectChanges();

    expect(element.textContent).toContain('Rendez-vous reporté');
  });
});
