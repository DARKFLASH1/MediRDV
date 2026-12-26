import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { HealthPage } from './health.page';

describe('HealthPage', () => {
  let httpTesting: HttpTestingController;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [HealthPage],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpTesting = TestBed.inject(HttpTestingController);
    await TestBed.compileComponents();
  });

  afterEach(() => {
    httpTesting.verify();
  });

  it('affiche l’état renvoyé par l’API', async () => {
    const fixture = TestBed.createComponent(HealthPage);

    // En zoneless, ngOnInit ne s'exécute qu'après la première synchronisation :
    // on attend que le composant soit stable pour que la requête parte.
    await fixture.whenStable();
    const requete = httpTesting.expectOne('/api/health');
    requete.flush({ statut: 'OK', base: 'OK', horodatage: '2026-12-26T10:00:00Z' });
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Application :');
    expect(element.textContent).toContain('Base de données :');
    expect(element.textContent).toContain('OK');
  });

  it('affiche une erreur quand l’API ne répond pas', async () => {
    const fixture = TestBed.createComponent(HealthPage);

    await fixture.whenStable();
    const requete = httpTesting.expectOne('/api/health');
    requete.error(new ProgressEvent('erreur réseau'));
    await fixture.whenStable();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent).toContain('Impossible de joindre');
  });
});
