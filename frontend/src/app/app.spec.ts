import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      // App injecte AuthService (HttpClient) et RouterLink (Router).
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([
          { path: 'connexion', children: [] },
          { path: '', children: [] },
        ]),
      ],
    }).compileComponents();
    localStorage.clear();
  });

  afterEach(() => {
    localStorage.clear();
  });

  it('se crée', () => {
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it("affiche le nom de l'application dans la barre d'outils", async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('mat-toolbar')?.textContent).toContain('MediRDV');
  });

  it("propose la connexion quand personne n'est connecté", async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Connexion');
    expect(element.textContent).toContain('Créer un compte');
  });

  it("affiche le nom de l'utilisateur connecté et un bouton déconnexion", async () => {
    const payload = btoa(
      JSON.stringify({
        sub: '1',
        email: 'm@x.fr',
        role: 'PATIENT',
        nom: 'Dupont',
        prenom: 'Marie',
      }),
    );
    localStorage.setItem('medirdv_token', `${btoa('{}')}.${payload}.sig`);

    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Marie Dupont');
    expect(element.textContent).toContain('Déconnexion');
    expect(element.textContent).not.toContain('Créer un compte');
  });
});
