import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { HealthService } from './health.service';

describe('HealthService', () => {
  let service: HealthService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(HealthService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // Échoue si une requête attendue n'a pas été faite ou si une autre reste ouverte.
    httpTesting.verify();
  });

  it('demande l’état à /api/health en GET', async () => {
    const reponse = { statut: 'OK', base: 'OK', horodatage: '2026-12-26T10:00:00Z' };

    const promesse = firstValueFrom(service.verifier());

    const requete = httpTesting.expectOne('/api/health');
    expect(requete.request.method).toBe('GET');
    requete.flush(reponse);

    expect(await promesse).toEqual(reponse);
  });
});
