import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RendezVous, RendezVousService } from './rendez-vous.service';

describe('RendezVousService', () => {
  let service: RendezVousService;
  let httpTesting: HttpTestingController;

  const RDV: RendezVous = {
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

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(RendezVousService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  it('réserve un créneau en envoyant médecin, début UTC et motif (P4)', () => {
    let resultat: RendezVous | undefined;
    service
      .reserver({
        medecinId: 10,
        debut: '2027-01-04T08:00:00Z',
        motif: 'Consultation de contrôle',
      })
      .subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/rendez-vous');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      medecinId: 10,
      debut: '2027-01-04T08:00:00Z',
      motif: 'Consultation de contrôle',
    });
    requete.flush(RDV);

    expect(resultat).toEqual(RDV);
    expect(resultat?.statut).toBe('RESERVE');
  });

  it('annule un rendez-vous par un DELETE sur son identifiant (P5)', () => {
    let resultat: RendezVous | undefined;
    service.annuler(99).subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/rendez-vous/99');
    expect(requete.request.method).toBe('DELETE');
    requete.flush({ ...RDV, statut: 'ANNULE' });

    expect(resultat?.statut).toBe('ANNULE');
  });
});
