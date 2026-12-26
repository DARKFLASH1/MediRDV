import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { InscriptionPage } from './inscription.page';

describe('InscriptionPage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [InscriptionPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
  });

  it("affiche les cinq champs du formulaire d'inscription", async () => {
    const fixture = TestBed.createComponent(InscriptionPage);
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelectorAll('input').length).toBe(5);
    expect(element.textContent).toContain('Créer un compte patient');
  });

  it('rappelle la règle RG-20 pour un mot de passe trop court', async () => {
    const fixture = TestBed.createComponent(InscriptionPage);
    await fixture.whenStable();

    const formulaire = fixture.componentInstance.formulaire;
    formulaire.controls.motDePasse.setValue('court');
    formulaire.controls.motDePasse.markAsTouched();

    expect(formulaire.controls.motDePasse.invalid).toBe(true);
    expect(fixture.componentInstance.erreurMotDePasse()).toContain('RG-20');
  });

  it('accepte un mot de passe de 8 caractères ou plus', async () => {
    const fixture = TestBed.createComponent(InscriptionPage);
    await fixture.whenStable();

    const formulaire = fixture.componentInstance.formulaire;
    formulaire.controls.motDePasse.setValue('12345678');

    expect(formulaire.controls.motDePasse.valid).toBe(true);
    expect(fixture.componentInstance.erreurMotDePasse()).toBeNull();
  });

  it("n'envoie rien tant que le formulaire est incomplet", async () => {
    const fixture = TestBed.createComponent(InscriptionPage);
    await fixture.whenStable();

    fixture.componentInstance.sInscrire();

    expect(fixture.componentInstance.formulaire.invalid).toBe(true);
    expect(fixture.componentInstance.erreur()).toBeNull();
  });
});
