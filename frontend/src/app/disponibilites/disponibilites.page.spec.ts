import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DisponibilitesPage } from './disponibilites.page';

describe('DisponibilitesPage', () => {
  let httpTesting: HttpTestingController;

  const PLAGE = { id: 10, jourSemaine: 1, heureDebut: '09:00', heureFin: '10:00' };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DisponibilitesPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  function page(): DisponibilitesPage {
    const fixture = TestBed.createComponent(DisponibilitesPage);
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecin/disponibilites').flush([PLAGE]);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('affiche les plages du médecin avec le rappel RG-09', async () => {
    const fixture = TestBed.createComponent(DisponibilitesPage);
    await fixture.whenStable();
    fixture.detectChanges();
    httpTesting.expectOne('/api/medecin/disponibilites').flush([PLAGE]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Lundi');
    expect(element.textContent).toContain('09:00 – 10:00');
    // Le rappel RG-09 est visible en permanence.
    expect(element.textContent).toContain('jamais');
    expect(element.textContent).toContain('RG-09');
  });

  it("n'envoie rien tant que les heures ne sont pas saisies", () => {
    const composant = page();
    composant.formulaire.setValue({ jourSemaine: 1, heureDebut: '', heureFin: '' });

    composant.creer();

    expect(composant.formulaire.invalid).toBe(true);
    httpTesting.expectNone('/api/medecin/disponibilites');
  });

  it('ajoute une plage et recharge la liste (RG-09 rappelé)', () => {
    const composant = page();
    composant.formulaire.setValue({ jourSemaine: 3, heureDebut: '14:00', heureFin: '17:00' });

    composant.creer();

    const requete = httpTesting.expectOne('/api/medecin/disponibilites');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      jourSemaine: 3,
      heureDebut: '14:00',
      heureFin: '17:00',
    });
    requete.flush({ id: 11, jourSemaine: 3, heureDebut: '14:00', heureFin: '17:00' });

    expect(composant.information()).toContain('RG-09');
    expect(composant.formulaire.getRawValue().heureDebut).toBe('');

    // La liste est rechargée pour montrer la nouvelle plage.
    httpTesting.expectOne('/api/medecin/disponibilites').flush([PLAGE]);
  });

  it('affiche le refus RG-08 du serveur (chevauchement)', () => {
    const composant = page();
    composant.formulaire.setValue({ jourSemaine: 1, heureDebut: '09:30', heureFin: '11:00' });

    composant.creer();

    httpTesting.expectOne('/api/medecin/disponibilites').flush(
      {
        message: 'Cette plage chevauche une plage déjà définie le même jour',
        code: 'RG-08',
      },
      { status: 400, statusText: 'Bad Request' },
    );

    // Le message du serveur s'affiche tel quel (les autres pages font pareil).
    expect(composant.erreur()).toBe('Cette plage chevauche une plage déjà définie le même jour');
    expect(composant.information()).toBeNull();
  });

  it("supprime une plage après confirmation affichant l'avertissement RG-09", () => {
    const composant = page();

    composant.demanderSuppression(PLAGE);
    expect(composant.aConfirmer()).toBe(10);

    composant.supprimer(PLAGE);

    const requete = httpTesting.expectOne('/api/medecin/disponibilites/10');
    expect(requete.request.method).toBe('DELETE');
    requete.flush(null);

    expect(composant.aConfirmer()).toBeNull();
    expect(composant.information()).toContain('RG-09');
    httpTesting.expectOne('/api/medecin/disponibilites').flush([]);
  });

  it("prépare le formulaire lors d'une modification (RG-09)", () => {
    const composant = page();

    composant.commencerEdition(PLAGE);

    expect(composant.enEdition()).toBe(10);
    expect(composant.formulaire.getRawValue()).toEqual({
      jourSemaine: 1,
      heureDebut: '09:00',
      heureFin: '10:00',
    });

    composant.creer();

    const requete = httpTesting.expectOne('/api/medecin/disponibilites/10');
    expect(requete.request.method).toBe('PUT');
    requete.flush(PLAGE);
    expect(composant.information()).toContain('modifiée');
    httpTesting.expectOne('/api/medecin/disponibilites').flush([PLAGE]);
  });
});
