import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MedecinService } from './medecin.service';

describe('MedecinService', () => {
  let service: MedecinService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(MedecinService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  it('liste les médecins du catalogue (P3)', () => {
    service.lister().subscribe((liste) => expect(liste).toHaveLength(1));

    const requete = httpTesting.expectOne('/api/medecins');
    expect(requete.request.method).toBe('GET');
    requete.flush([{ id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' }]);
  });

  it('transmet les filtres de recherche en paramètres (P2)', () => {
    service.lister({ specialite: 'Cardiologie', nom: 'ben' }).subscribe((liste) => {
      expect(liste).toHaveLength(1);
    });

    const requete = httpTesting.expectOne(
      (r) =>
        r.url === '/api/medecins' &&
        r.params.get('specialite') === 'Cardiologie' &&
        r.params.get('nom') === 'ben',
    );
    expect(requete.request.method).toBe('GET');
    requete.flush([{ id: 10, nom: 'Benali', prenom: 'Karim', specialite: 'Cardiologie' }]);
  });

  it('n’envoie pas de paramètre vide pour un filtre non renseigné (P2)', () => {
    service.lister({ specialite: undefined, nom: 'ben' }).subscribe();

    const requete = httpTesting.expectOne((r) => r.url === '/api/medecins');
    expect(requete.request.params.has('specialite')).toBe(false);
    expect(requete.request.params.get('nom')).toBe('ben');
    requete.flush([]);
  });

  it('consulte les créneaux libres dun médecin', () => {
    service.creneaux(10).subscribe((profil) => expect(profil.jours).toHaveLength(1));

    const requete = httpTesting.expectOne('/api/medecins/10/creneaux');
    expect(requete.request.method).toBe('GET');
    requete.flush({
      medecinId: 10,
      nom: 'Benali',
      prenom: 'Karim',
      specialite: 'Cardiologie',
      dureeConsultationMinutes: 30,
      fuseau: 'Europe/Paris',
      jours: [{ date: '2027-01-04', creneaux: [] }],
    });
  });

  it('renvoie une liste vide de jours quand aucun créneau nest disponible', () => {
    service.creneaux(10).subscribe((profil) => expect(profil.jours).toEqual([]));

    httpTesting
      .expectOne('/api/medecins/10/creneaux')
      .flush({ medecinId: 10, fuseau: 'Europe/Paris', jours: [] });
  });
});
