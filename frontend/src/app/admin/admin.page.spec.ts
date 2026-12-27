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

  /** Le composant enfant charge le catalogue à l'initialisation. */
  function flushSpecialites() {
    httpTesting.expectOne('/api/admin/specialites').flush([]);
  }

  function page(): AdminPage {
    const fixture = TestBed.createComponent(AdminPage);
    fixture.detectChanges();
    flushSpecialites();
    return fixture.componentInstance;
  }

  it("affiche le formulaire de création d'un compte secrétaire", async () => {
    const fixture = TestBed.createComponent(AdminPage);
    await fixture.whenStable();
    fixture.detectChanges();
    flushSpecialites();
    const element = fixture.nativeElement as HTMLElement;

    // Les 3 champs du formulaire de création de compte (le 4e champ de la
    // page est celui du composant enfant « spécialités »).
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
