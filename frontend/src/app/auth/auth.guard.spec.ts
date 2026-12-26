import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, GuardResult, Router, UrlTree } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { gardeConnexion } from './auth.guard';

/** Jeton factice : header.payload.signature. */
function fabriquerJeton(role: string): string {
  const entete = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const corps = btoa(
    JSON.stringify({ sub: '1', email: 'x@y.fr', role, nom: 'Test', prenom: 'Test' }),
  );
  return `${entete}.${corps}.signature`;
}

function routeAvecRoles(roles?: string[]): ActivatedRouteSnapshot {
  return { data: roles ? { roles } : {} } as ActivatedRouteSnapshot;
}

function appelerLaGarde(roles?: string[]): GuardResult {
  return TestBed.runInInjectionContext(() =>
    gardeConnexion(routeAvecRoles(roles), {} as never),
  ) as GuardResult;
}

describe('gardeConnexion', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
  });

  afterEach(() => {
    localStorage.clear();
  });

  it("redirige vers /connexion quand personne n'est connecté", () => {
    const resultat = appelerLaGarde();

    expect(resultat).toBeInstanceOf(UrlTree);
    expect((resultat as UrlTree).toString()).toBe('/connexion');
  });

  it('laisse passer un utilisateur connecté sans rôle exigé', () => {
    localStorage.setItem('medirdv_token', fabriquerJeton('PATIENT'));

    expect(appelerLaGarde()).toBe(true);
  });

  it('laisse passer quand le rôle correspond', () => {
    localStorage.setItem('medirdv_token', fabriquerJeton('ADMIN'));

    expect(appelerLaGarde(['ADMIN'])).toBe(true);
  });

  it("renvoie à l'accueil quand le rôle ne correspond pas", () => {
    localStorage.setItem('medirdv_token', fabriquerJeton('PATIENT'));

    const resultat = appelerLaGarde(['ADMIN']);

    expect(resultat).toBeInstanceOf(UrlTree);
    expect((resultat as UrlTree).toString()).toBe('/');
  });

  it("refuse l'accès même si le service d'authentification existe", () => {
    // Garde-fou : la garde doit lire l'état courant, pas un cache.
    const auth = TestBed.inject(AuthService);
    expect(auth.estConnecte()).toBe(false);
    expect(appelerLaGarde()).toBeInstanceOf(UrlTree);
  });
});
