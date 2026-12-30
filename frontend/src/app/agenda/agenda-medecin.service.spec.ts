import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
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
});
