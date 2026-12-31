import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { AgendaMedecin, AgendaMedecinService } from './agenda-medecin.service';

describe('AgendaMedecinService', () => {
  let service: AgendaMedecinService;
  let httpTesting: HttpTestingController;

  const AGENDA: AgendaMedecin = {
    fuseau: 'Europe/Paris',
    dateDebut: '2027-01-04',
    dateFin: '2027-01-10',
    vue: 'SEMAINE',
    rendezVous: [],
  };

  const RDV_ARRIVE: RendezVous = {
    id: 7,
    medecinId: 10,
    nomMedecin: 'Benali',
    prenomMedecin: 'Karim',
    specialite: 'Cardiologie',
    patientId: 5,
    nomPatient: 'Martin',
    prenomPatient: 'Claire',
    telephonePatient: '0600000000',
    debut: '2027-01-06T09:00:00Z',
    fin: '2027-01-06T09:30:00Z',
    statut: 'ARRIVE',
    motif: 'Contrôle',
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AgendaMedecinService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it("charge l'agenda sans paramètre : le serveur prend aujourd'hui et la semaine", () => {
    let resultat: AgendaMedecin | undefined;
    service.charger().subscribe((agenda) => (resultat = agenda));

    const requete = httpTesting.expectOne('/api/medecin/agenda');
    expect(requete.request.method).toBe('GET');
    requete.flush(AGENDA);

    expect(resultat).toEqual(AGENDA);
  });

  it('transmet la date locale et la vue demandées (M2)', () => {
    service.charger('2027-01-06', 'JOUR').subscribe();

    const requete = httpTesting.expectOne('/api/medecin/agenda?date=2027-01-06&vue=JOUR');
    expect(requete.request.method).toBe('GET');
    requete.flush({ ...AGENDA, dateDebut: '2027-01-06', dateFin: '2027-01-06', vue: 'JOUR' });
  });

  it('clôture un rendez-vous : POST /api/medecin/rendez-vous/{id}/terminer (M3)', () => {
    let resultat: RendezVous | undefined;
    service.terminer(7).subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/medecin/rendez-vous/7/terminer');
    expect(requete.request.method).toBe('POST');
    requete.flush({ ...RDV_ARRIVE, statut: 'TERMINE' });

    expect(resultat?.id).toBe(7);
    expect(resultat?.statut).toBe('TERMINE');
  });
});
