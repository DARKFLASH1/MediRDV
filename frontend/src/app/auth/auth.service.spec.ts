import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';

/** Fabrique un JWT factice (header.payload.signature) pour les tests. */
function fabriquerJeton(payload: Record<string, unknown>): string {
  const entete = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const corps = btoa(JSON.stringify(payload));
  return `${entete}.${corps}.signature-factice`;
}

const JETON = fabriquerJeton({
  sub: '1',
  email: 'marie@example.fr',
  role: 'PATIENT',
  nom: 'Dupont',
  prenom: 'Marie',
});

const REPONSE = {
  token: JETON,
  type: 'Bearer',
  expireDansSecondes: 1800,
  role: 'PATIENT',
  nom: 'Dupont',
  prenom: 'Marie',
};

/** Routes minimales : deconnexion() navigue vers /connexion, il faut un match. */
const ROUTES_DE_TEST = [
  { path: 'connexion', children: [] },
  { path: '', children: [] },
];

describe('AuthService', () => {
  let service: AuthService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(ROUTES_DE_TEST)],
    });
    service = TestBed.inject(AuthService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
    localStorage.clear();
  });

  it('range le jeton reçu et décode le rôle (inscription)', async () => {
    const promesse = firstValueFrom(
      service.inscription({
        nom: 'Dupont',
        prenom: 'Marie',
        telephone: '06 12 34 56 78',
        email: 'marie@example.fr',
        motDePasse: 'motdepasse123',
      }),
    );

    const requete = httpTesting.expectOne('/api/auth/inscription');
    expect(requete.request.method).toBe('POST');
    requete.flush(REPONSE);
    await promesse;

    expect(localStorage.getItem('medirdv_token')).toBe(JETON);
    expect(service.utilisateur()?.email).toBe('marie@example.fr');
    expect(service.utilisateur()?.role).toBe('PATIENT');
    expect(service.estConnecte()).toBe(true);
    expect(service.aLeRole('PATIENT')).toBe(true);
    expect(service.aLeRole('ADMIN')).toBe(false);
  });

  it('range aussi le jeton à la connexion', async () => {
    const promesse = firstValueFrom(
      service.connexion({ email: 'marie@example.fr', motDePasse: 'motdepasse123' }),
    );

    httpTesting.expectOne('/api/auth/connexion').flush(REPONSE);
    await promesse;

    expect(service.token).toBe(JETON);
  });

  it('efface le jeton à la déconnexion', async () => {
    const promesse = firstValueFrom(
      service.connexion({ email: 'marie@example.fr', motDePasse: 'motdepasse123' }),
    );
    httpTesting.expectOne('/api/auth/connexion').flush(REPONSE);
    await promesse;

    service.deconnexion();

    expect(localStorage.getItem('medirdv_token')).toBeNull();
    expect(service.utilisateur()).toBeNull();
    expect(service.estConnecte()).toBe(false);
  });

  it('ignore un jeton illisible rangé en localStorage', () => {
    // Un jeton corrompu ne doit jamais donner un « utilisateur » inventé.
    localStorage.setItem('medirdv_token', 'pas-un-jeton');

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter(ROUTES_DE_TEST)],
    });
    const serviceFrais = TestBed.inject(AuthService);

    expect(serviceFrais.utilisateur()).toBeNull();
    expect(localStorage.getItem('medirdv_token')).toBeNull();
  });
});
