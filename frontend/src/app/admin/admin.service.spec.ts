import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { AdminService } from './admin.service';

describe('AdminService', () => {
  let service: AdminService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // Échoue si une requête attendue n'a pas été faite ou si une autre reste ouverte.
    httpTesting.verify();
  });

  it('crée un secrétaire via POST /api/admin/secretaires', async () => {
    const demande = { nom: 'Martin', prenom: 'Claire', email: 'claire@example.fr' };
    const reponse = {
      id: 7,
      ...demande,
      role: 'SECRETAIRE',
      motDePasseTemporaire: 'aB3xY7kQ2mNz',
    };

    const promesse = firstValueFrom(service.creerSecretaire(demande));

    const requete = httpTesting.expectOne('/api/admin/secretaires');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual(demande);
    requete.flush(reponse);

    expect(await promesse).toEqual(reponse);
  });
});
