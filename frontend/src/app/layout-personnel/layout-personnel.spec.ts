import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { LayoutPersonnel } from './layout-personnel';

function jeton(role: string, nom: string, prenom: string): string {
  const payload = btoa(JSON.stringify({ sub: '1', email: 'x@y.fr', role, nom, prenom }));
  return `${btoa('{}')}.${payload}.sig`;
}

describe('LayoutPersonnel', () => {
  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [LayoutPersonnel],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
  });

  afterEach(() => localStorage.clear());

  it('affiche les entrées du médecin, son identité et la déconnexion', () => {
    localStorage.setItem('medirdv_token', jeton('MEDECIN', 'Benali', 'Karim'));
    const fixture = TestBed.createComponent(LayoutPersonnel);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Mon agenda');
    expect(element.textContent).toContain('Mes disponibilités');
    expect(element.textContent).not.toContain('Tableau du jour');
    expect(element.textContent).toContain('Karim Benali');
    expect(element.textContent).toContain('Médecin');
    expect(element.textContent).toContain('Se déconnecter');
  });

  it('affiche les entrées de la secrétaire', () => {
    localStorage.setItem('medirdv_token', jeton('SECRETAIRE', 'Ndiaye', 'Fatou'));
    const fixture = TestBed.createComponent(LayoutPersonnel);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.textContent).toContain('Tableau du jour');
    expect(element.textContent).not.toContain('Mon agenda');
    expect(element.textContent).toContain('Fatou Ndiaye');
    expect(element.textContent).toContain('Secrétaire');
  });
});
