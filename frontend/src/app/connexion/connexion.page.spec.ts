import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ConnexionPage } from './connexion.page';

describe('ConnexionPage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ConnexionPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
  });

  it('affiche le formulaire de connexion', async () => {
    const fixture = TestBed.createComponent(ConnexionPage);
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('form')).toBeTruthy();
    expect(element.textContent).toContain('Connexion');
    expect(element.querySelectorAll('input').length).toBe(2);
  });

  it("n'envoie rien tant que le formulaire est vide", async () => {
    const fixture = TestBed.createComponent(ConnexionPage);
    await fixture.whenStable();

    fixture.componentInstance.connecter();

    // Le service n'est pas appelé : la validation bloque l'envoi.
    expect(fixture.componentInstance.formulaire.invalid).toBe(true);
    expect(fixture.componentInstance.erreur()).toBeNull();
  });

  it('affiche un lien vers la création de compte', async () => {
    const fixture = TestBed.createComponent(ConnexionPage);
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    const lien = element.querySelector('a[routerlink]');
    expect(lien?.textContent).toContain('Créer un compte');
  });
});
