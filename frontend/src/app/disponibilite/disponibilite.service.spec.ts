import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DisponibiliteService } from './disponibilite.service';

describe('DisponibiliteService', () => {
  let service: DisponibiliteService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DisponibiliteService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  it('liste les disponibilités du médecin connecté', () => {
    service.lister().subscribe((liste) => expect(liste).toHaveLength(1));

    const requete = httpTesting.expectOne('/api/medecin/disponibilites');
    expect(requete.request.method).toBe('GET');
    requete.flush([{ id: 1, jourSemaine: 1, heureDebut: '09:00', heureFin: '10:00' }]);
  });

  it('crée une plage avec le formulaire (M1)', () => {
    const demande = { jourSemaine: 3, heureDebut: '14:00', heureFin: '17:00' };
    service.creer(demande).subscribe();

    const requete = httpTesting.expectOne('/api/medecin/disponibilites');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual(demande);
    requete.flush({ id: 7, ...demande });
  });

  it("modifie une plage par son identifiant (RG-09 : l'API ne touche que la plage)", () => {
    const demande = { jourSemaine: 1, heureDebut: '09:15', heureFin: '10:45' };
    service.modifier(7, demande).subscribe();

    const requete = httpTesting.expectOne('/api/medecin/disponibilites/7');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual(demande);
    requete.flush({ id: 7, ...demande });
  });

  it('supprime une plage', () => {
    service.supprimer(7).subscribe();

    const requete = httpTesting.expectOne('/api/medecin/disponibilites/7');
    expect(requete.request.method).toBe('DELETE');
    requete.flush(null);
  });
});
