import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ANIMATION_MODULE_TYPE } from '@angular/core';
import { provideRouter } from '@angular/router';
import { CreneauxMedecin } from '../medecin/medecin.service';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { PatientResume } from './secretariat.service';
import { ReservationPatientPage } from './reservation-patient.page';

describe('ReservationPatientPage', () => {
  let httpTesting: HttpTestingController;

  const MEDECINS = [
    { id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' },
    { id: 11, nom: 'Lefèvre', prenom: 'Élodie', specialite: 'Pédiatrie' },
  ];

  const PATIENT: PatientResume = {
    id: 8,
    nom: 'Martin',
    prenom: 'Claire',
    email: 'claire@example.fr',
    telephone: '0601020304',
  };

  const CRENEAUX: CreneauxMedecin = {
    medecinId: 10,
    nom: 'Benali',
    prenom: 'Karim',
    specialite: 'Cardiologie',
    dureeConsultationMinutes: 30,
    fuseau: 'Europe/Paris',
    jours: [
      {
        date: '2027-01-11',
        creneaux: [
          { debut: '2027-01-11T09:00:00Z', fin: '2027-01-11T09:30:00Z' },
          { debut: '2027-01-11T09:30:00Z', fin: '2027-01-11T10:00:00Z' },
        ],
      },
    ],
  };

  const RDV_CREE: RendezVous = {
    id: 77,
    medecinId: 10,
    nomMedecin: 'Benali',
    prenomMedecin: 'Karim',
    specialite: 'Cardiologie',
    patientId: 8,
    nomPatient: 'Martin',
    prenomPatient: 'Claire',
    telephonePatient: '0601020304',
    debut: '2027-01-11T09:00:00Z',
    fin: '2027-01-11T09:30:00Z',
    statut: 'RESERVE',
    motif: 'Douleur abdominale',
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ReservationPatientPage],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ANIMATION_MODULE_TYPE, useValue: 'NoopAnimations' },
      ],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  /** Ouvre la page et consomme le chargement initial des médecins. */
  function ouvrir(): ReservationPatientPage {
    const fixture = TestBed.createComponent(ReservationPatientPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecins').flush(MEDECINS);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  /** Étape 1 complète : recherche du patient puis sélection du premier résultat. */
  function choisirPatient(page: ReservationPatientPage): void {
    page.recherche.setValue('Martin');
    page.rechercher();
    httpTesting
      .expectOne(
        (r) => r.url === '/api/secretariat/patients' && r.params.get('recherche') === 'Martin',
      )
      .flush([PATIENT]);
    page.choisirPatient(PATIENT);
  }

  it('refuse un terme de recherche trop court sans appel serveur (SE5, RG-10)', () => {
    const page = ouvrir();

    page.recherche.setValue('a');
    page.rechercher();

    expect(page.erreurRecherche()).toContain('au moins 2 caractères');
    expect(page.patients()).toBeNull();
    httpTesting.expectNone((r) => r.url === '/api/secretariat/patients');
  });

  it('affiche le message « compte à créer » quand aucun patient ne correspond (SE5)', () => {
    const page = ouvrir();

    page.recherche.setValue('Inexistant');
    page.rechercher();
    httpTesting.expectOne((r) => r.url === '/api/secretariat/patients').flush([]);

    // Point ouvert 3 : un patient sans compte n'est pas en base.
    expect(page.patients()).toEqual([]);
    expect(page.erreurRecherche()).toBeNull();
  });

  it('affiche le refus serveur de la recherche sans planter (SE5)', () => {
    const page = ouvrir();

    page.recherche.setValue('Martin');
    page.rechercher();
    httpTesting
      .expectOne((r) => r.url === '/api/secretariat/patients')
      .flush(
        { message: 'Saisissez au moins 2 caractères pour rechercher un patient (nom ou email)' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(page.erreurRecherche()).toContain('au moins 2 caractères');
  });

  it('choisit un patient puis charge les créneaux du médecin (SE5)', () => {
    const page = ouvrir();
    choisirPatient(page);

    expect(page.patient()?.id).toBe(8);

    page.changerMedecin(10);
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    expect(page.creneaux()?.jours.length).toBe(1);
    expect(page.selection()).toBeNull();
  });

  it('réserve le créneau choisi pour le patient puis recharge les créneaux (SE5, RG-16)', () => {
    const page = ouvrir();
    choisirPatient(page);
    page.changerMedecin(10);
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    page.selectionner('2027-01-11', CRENEAUX.jours[0].creneaux[0], '09:00');
    page.formulaire.setValue({ motif: 'Douleur abdominale' });
    page.reserver();

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      patientId: 8,
      medecinId: 10,
      debut: '2027-01-11T09:00:00Z',
      motif: 'Douleur abdominale',
    });
    requete.flush(RDV_CREE);
    // Le créneau réservé n'est plus libre : rechargement (RG-05).
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    expect(page.confirmation()?.id).toBe(77);
    expect(page.selection()).toBeNull();
    expect(page.formulaire.getRawValue().motif).toBe('');
    expect(page.erreurReservation()).toBeNull();
  });

  it('refuse la validation sans motif et sans appel serveur (SE5, RG-14)', () => {
    const page = ouvrir();
    choisirPatient(page);
    page.changerMedecin(10);
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    page.selectionner('2027-01-11', CRENEAUX.jours[0].creneaux[0], '09:00');
    page.formulaire.setValue({ motif: '   ' });
    page.reserver();

    expect(page.erreurReservation()).toContain('motif de consultation est obligatoire');
    httpTesting.expectNone((r) => r.url === '/api/secretariat/rendez-vous');
  });

  it('affiche un créneau pris sans perdre le patient choisi (SE5, RG-01)', () => {
    const page = ouvrir();
    choisirPatient(page);
    page.changerMedecin(10);
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    page.selectionner('2027-01-11', CRENEAUX.jours[0].creneaux[0], '09:00');
    page.formulaire.setValue({ motif: 'Contrôle' });
    page.reserver();

    httpTesting
      .expectOne('/api/secretariat/rendez-vous')
      .flush(
        { message: "Ce créneau n'est plus disponible : choisissez-en un autre" },
        { status: 409, statusText: 'Conflict' },
      );
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    expect(page.erreurReservation()).toContain("Ce créneau n'est plus disponible");
    expect(page.selection()).toBeNull();
    // Le patient choisi reste en place pour un nouvel essai.
    expect(page.patient()?.id).toBe(8);
  });

  it('revenir à la recherche efface le patient et les créneaux (SE5)', () => {
    const page = ouvrir();
    choisirPatient(page);
    page.changerMedecin(10);
    httpTesting.expectOne('/api/medecins/10/creneaux').flush(CRENEAUX);

    page.changerDePatient();

    expect(page.patient()).toBeNull();
    expect(page.creneaux()).toBeNull();
    expect(page.selection()).toBeNull();
  });
});
