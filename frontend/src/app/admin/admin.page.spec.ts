import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AdminPage } from './admin.page';

describe('AdminPage', () => {
  let httpTesting: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
    localStorage.clear();
  });

  afterEach(() => {
    httpTesting.verify();
    localStorage.clear();
  });

  /**
   * Les composants enfants chargent leurs données à l'initialisation : le
   * catalogue deux fois (« spécialités » et « médecins » le consultent chacun),
   * la liste des médecins une fois et la liste des comptes (A4) une fois.
   * `match` recueille les deux appels simultanés là où `expectOne` exigerait
   * une requête unique.
   */
  function flushEnfants() {
    httpTesting.match('/api/admin/specialites').forEach((requete) => requete.flush([]));
    httpTesting.expectOne('/api/admin/medecins').flush([]);
    httpTesting.expectOne('/api/admin/comptes').flush([]);
  }

  function page(): AdminPage {
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();
    flushEnfants();
    return fixture.componentInstance;
  }

  it("affiche le formulaire de création d'un compte secrétaire", async () => {
    const fixture = TestBed.createComponent(AdminPage);
    await fixture.whenStable();
    fixture.detectChanges();
    flushEnfants();
    const element = fixture.nativeElement as HTMLElement;

    // Les 3 champs du formulaire de création de compte (les autres formulaires
    // de la page appartiennent aux composants enfants « spécialités » et
    // « médecins », hors de .espace).
    expect(element.querySelectorAll('.espace form input').length).toBe(3);
    expect(element.textContent).toContain('Créer le compte secrétaire');
    expect(element.textContent).toContain('ADMIN');
  });

  it("n'envoie rien tant que le formulaire est vide", () => {
    const composant = page();

    composant.creerSecretaire();

    expect(composant.formulaire.invalid).toBe(true);
    expect(composant.erreur()).toBeNull();
    // Aucune requête HTTP n'est partie.
    httpTesting.expectNone('/api/admin/secretaires');
  });

  it('affiche le mot de passe temporaire une seule fois après création (RG-19)', () => {
    const composant = page();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
    });

    composant.creerSecretaire();

    const requete = httpTesting.expectOne('/api/admin/secretaires');
    requete.flush({
      id: 7,
      email: 'claire@example.fr',
      nom: 'Martin',
      prenom: 'Claire',
      role: 'SECRETAIRE',
      motDePasseTemporaire: 'aB3xY7kQ2mNz',
    });

    expect(composant.compteCree()?.motDePasseTemporaire).toBe('aB3xY7kQ2mNz');
    // Le formulaire est vidé : rien ne conserve le mot de passe côté saisie.
    expect(composant.formulaire.controls.email.value).toBe('');

    // Fermeture de l'aperçu : le mot de passe disparaît de l'affichage.
    composant.fermerApercu();
    expect(composant.compteCree()).toBeNull();
  });

  it("affiche le message du serveur quand l'email est déjà utilisé (RG-10)", () => {
    const composant = page();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
    });

    composant.creerSecretaire();

    httpTesting
      .expectOne('/api/admin/secretaires')
      .flush(
        { message: 'Un compte existe déjà avec cet email', code: 'RG-10' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(composant.erreur()).toBe('Un compte existe déjà avec cet email');
    expect(composant.compteCree()).toBeNull();
  });
});
