import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RendezVous } from '../rendezvous/rendez-vous.service';
import { SecretariatService, TableauJour } from './secretariat.service';

describe('SecretariatService', () => {
  let service: SecretariatService;
  let httpTesting: HttpTestingController;

  const RDV: RendezVous = {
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
    statut: 'CONFIRME',
    motif: 'Contrôle',
  };

  const TABLEAU: TableauJour = {
    fuseau: 'Europe/Paris',
    date: '2027-01-06',
    rendezVous: [RDV],
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SecretariatService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('sans paramètre, le serveur renvoie aujourd’hui, tous les médecins et statuts (SE1)', () => {
    let resultat: TableauJour | undefined;
    service.charger().subscribe((tableau) => (resultat = tableau));

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous');
    expect(requete.request.method).toBe('GET');
    expect(requete.request.params.keys()).toEqual([]);
    requete.flush(TABLEAU);

    expect(resultat).toEqual(TABLEAU);
  });

  it('transmet la date, le médecin et le statut demandés', () => {
    service.charger('2027-01-06', 10, 'ARRIVE').subscribe();

    const requete = httpTesting.expectOne(
      (r) =>
        r.url === '/api/secretariat/rendez-vous' &&
        r.params.get('date') === '2027-01-06' &&
        r.params.get('medecinId') === '10' &&
        r.params.get('statut') === 'ARRIVE',
    );
    expect(requete.request.method).toBe('GET');
    requete.flush(TABLEAU);
  });

  it('n’envoie pas un filtre vide (null ou chaîne vide)', () => {
    service.charger(null, null, null).subscribe();

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous');
    expect(requete.request.params.keys()).toEqual([]);
    requete.flush(TABLEAU);
  });

  it('marque un patient comme absent : POST /api/secretariat/rendez-vous/{id}/absence (SE3)', () => {
    let resultat: RendezVous | undefined;
    service.marquerAbsent(7).subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/7/absence');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toBeNull();
    requete.flush({ ...RDV, statut: 'ABSENT' });

    expect(resultat?.id).toBe(7);
    expect(resultat?.statut).toBe('ABSENT');
  });

  it('change le statut : POST /api/secretariat/rendez-vous/{id}/statut (SE4)', () => {
    let resultat: RendezVous | undefined;
    service.changerStatut(7, 'CONFIRME').subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/7/statut');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ statut: 'CONFIRME' });
    requete.flush({ ...RDV, statut: 'CONFIRME' });

    expect(resultat?.id).toBe(7);
    expect(resultat?.statut).toBe('CONFIRME');
  });

  it('marque un patient comme arrivé : POST /api/secretariat/rendez-vous/{id}/arrivee (SE2)', () => {
    let resultat: RendezVous | undefined;
    service.marquerArrive(7).subscribe((rdv) => (resultat = rdv));

    const requete = httpTesting.expectOne('/api/secretariat/rendez-vous/7/arrivee');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toBeNull();
    requete.flush({ ...RDV, statut: 'ARRIVE' });

    expect(resultat?.id).toBe(7);
    expect(resultat?.statut).toBe('ARRIVE');
  });
});
