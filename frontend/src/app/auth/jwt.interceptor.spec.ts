import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { intercepteurJeton } from './jwt.interceptor';
import { HttpClient } from '@angular/common/http';

/** Jeton factice au format header.payload.signature (sinon AuthService le purge). */
function jetonFactice(): string {
  const entete = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const corps = btoa(JSON.stringify({ sub: '1', email: 'x@y.fr', role: 'PATIENT' }));
  return `${entete}.${corps}.signature`;
}

describe('intercepteurJeton', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;

  function configure(): void {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([intercepteurJeton])),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'connexion', children: [] },
          { path: '', children: [] },
        ]),
      ],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  }

  afterEach(() => {
    localStorage.clear();
    httpTesting.verify();
  });

  it("ajoute l'en-tête Authorization quand un jeton est rangé", () => {
    localStorage.setItem('medirdv_token', jetonFactice());
    configure();

    http.get('/api/health').subscribe();

    const requete = httpTesting.expectOne('/api/health');
    expect(requete.request.headers.get('Authorization')).toBe(`Bearer ${jetonFactice()}`);
    requete.flush({ statut: 'OK' });
  });

  it("n'ajoute aucun en-tête sans jeton", () => {
    configure();

    http.get('/api/health').subscribe();

    const requete = httpTesting.expectOne('/api/health');
    expect(requete.request.headers.has('Authorization')).toBe(false);
    requete.flush({ statut: 'OK' });
  });

  it('déconnecte sur un 401 hors des appels de connexion', () => {
    localStorage.setItem('medirdv_token', jetonFactice());
    configure();

    let recu401 = false;
    http.get('/api/admin/secretaires').subscribe({
      error: (erreur) => (recu401 = erreur.status === 401),
    });

    httpTesting.expectOne('/api/admin/secretaires').flush('refusé', {
      status: 401,
      statusText: 'Unauthorized',
    });

    expect(recu401).toBe(true);
    // Le jeton mort est purgé : l'utilisateur sera redirigé par la garde.
    expect(localStorage.getItem('medirdv_token')).toBeNull();
  });

  it("ne déconnecte pas sur le refus d'une tentative de connexion", () => {
    configure();

    http.post('/api/auth/connexion', {}).subscribe({ error: () => {} });

    httpTesting.expectOne('/api/auth/connexion').flush('mauvais identifiants', {
      status: 401,
      statusText: 'Unauthorized',
    });

    // Sinon : boucle infinie (401 → déconnexion → navigation → …).
    expect(localStorage.getItem('medirdv_token')).toBeNull();
  });
});
