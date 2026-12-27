import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { SpecialiteService } from './specialite.service';

describe('SpecialiteService', () => {
  let service: SpecialiteService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SpecialiteService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // Échoue si une requête attendue n'a pas été faite ou si une autre reste ouverte.
    httpTesting.verify();
  });

  it('liste les spécialités via GET /api/admin/specialites', async () => {
    const specialites = [
      { id: 1, nom: 'Cardiologie' },
      { id: 2, nom: 'Dermatologie' },
    ];

    const promesse = firstValueFrom(service.lister());

    const requete = httpTesting.expectOne('/api/admin/specialites');
    expect(requete.request.method).toBe('GET');
    requete.flush(specialites);

    expect(await promesse).toEqual(specialites);
  });

  it('crée une spécialité via POST avec le nom saisi', async () => {
    const promesse = firstValueFrom(service.creer('Cardiologie'));

    const requete = httpTesting.expectOne('/api/admin/specialites');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ nom: 'Cardiologie' });
    requete.flush({ id: 7, nom: 'Cardiologie' });

    expect(await promesse).toEqual({ id: 7, nom: 'Cardiologie' });
  });

  it('renomme une spécialité via PUT', async () => {
    const promesse = firstValueFrom(service.renommer(7, 'Cardiologie pédiatrique'));

    const requete = httpTesting.expectOne('/api/admin/specialites/7');
    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ nom: 'Cardiologie pédiatrique' });
    requete.flush({ id: 7, nom: 'Cardiologie pédiatrique' });

    expect(await promesse).toEqual({ id: 7, nom: 'Cardiologie pédiatrique' });
  });

  it('supprime une spécialité via DELETE', async () => {
    const promesse = firstValueFrom(service.supprimer(7));

    const requete = httpTesting.expectOne('/api/admin/specialites/7');
    expect(requete.request.method).toBe('DELETE');
    requete.flush(null);

    expect(await promesse).toBeNull();
  });
});
