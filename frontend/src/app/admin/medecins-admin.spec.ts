import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MedecinsAdminComponent } from './medecins-admin';

describe('MedecinsAdminComponent', () => {
  let httpTesting: HttpTestingController;

  const MEDECIN = {
    id: 7,
    email: 'claire@example.fr',
    nom: 'Martin',
    prenom: 'Claire',
    specialite: 'Cardiologie',
    dureeConsultationMinutes: 30,
    actif: true,
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MedecinsAdminComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
  });

  function charger(): MedecinsAdminComponent {
    const fixture = TestBed.createComponent(MedecinsAdminComponent);
    fixture.detectChanges();
    // Chargement initial : catalogue pour le liste déroulante, puis liste.
    httpTesting.expectOne('/api/admin/specialites').flush([{ id: 1, nom: 'Cardiologie' }]);
    httpTesting.expectOne('/api/admin/medecins').flush([MEDECIN]);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  it('affiche les médecins et le catalogue de spécialités', () => {
    const composant = charger();

    expect(composant.liste()).toHaveLength(1);
    expect(composant.liste()[0].specialite).toBe('Cardiologie');
    expect(composant.specialites()).toHaveLength(1);
  });

  it("n'envoie rien tant que la spécialité n'est pas choisie (A1)", () => {
    const composant = charger();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
      specialiteId: null,
      dureeConsultationMinutes: null,
    });

    composant.creer();

    expect(composant.formulaire.invalid).toBe(true);
    httpTesting.expectNone('/api/admin/medecins');
  });

  it('crée un compte médecin avec la spécialité choisie', () => {
    const composant = charger();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
      specialiteId: 1,
      dureeConsultationMinutes: 45,
    });

    composant.creer();

    const requete = httpTesting.expectOne('/api/admin/medecins');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
      specialiteId: 1,
      dureeConsultationMinutes: 45,
    });
    requete.flush({ ...MEDECIN, role: 'MEDECIN', motDePasseTemporaire: 'MotDePasse1234' });

    // Le mot de passe temporaire s'affiche une fois, puis le formulaire est vide.
    expect(composant.compteCree()?.motDePasseTemporaire).toBe('MotDePasse1234');
    expect(composant.formulaire.getRawValue().nom).toBe('');

    // La liste est rechargée pour montrer le nouveau médecin.
    httpTesting.expectOne('/api/admin/medecins').flush([MEDECIN]);
  });

  it('une durée vide part en null : le serveur applique 30 min (A1)', () => {
    const composant = charger();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
      specialiteId: 1,
      dureeConsultationMinutes: null,
    });

    composant.creer();

    const requete = httpTesting.expectOne('/api/admin/medecins');
    expect(requete.request.body.dureeConsultationMinutes).toBeNull();
    requete.flush({ ...MEDECIN, role: 'MEDECIN', motDePasseTemporaire: 'MotDePasse1234' });
    httpTesting.expectOne('/api/admin/medecins').flush([MEDECIN]);
  });

  it("affiche le message du serveur quand l'email est déjà utilisé (RG-10)", () => {
    const composant = charger();
    composant.formulaire.setValue({
      nom: 'Martin',
      prenom: 'Claire',
      email: 'claire@example.fr',
      specialiteId: 1,
      dureeConsultationMinutes: null,
    });

    composant.creer();

    httpTesting
      .expectOne('/api/admin/medecins')
      .flush(
        { message: 'Un compte existe déjà avec cet email', code: 'RG-10' },
        { status: 400, statusText: 'Bad Request' },
      );

    expect(composant.erreur()).toBe('Un compte existe déjà avec cet email');
    expect(composant.compteCree()).toBeNull();
  });
});
