import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RevueService } from './revue.service';

describe('RevueService', () => {
  let service: RevueService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(RevueService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste les revues en attente', () => {
    service.lister('EN_ATTENTE', 0, 10).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/reviews');
    expect(req.request.params.get('statut')).toBe('EN_ATTENTE');
    req.flush({ content: [], page: 0, size: 10, totalElements: 0 });
  });

  it('envoie une décision VALIDER avec le verrou, sans masque', () => {
    service.decider('r1', 'VALIDER', 3, 'ok', null).subscribe();
    const req = http.expectOne('/api/v1/reviews/r1/decision');
    const corps = req.request.body as FormData;
    expect(corps.get('type')).toBe('VALIDER');
    expect(corps.get('verrou')).toBe('3');
    expect(corps.get('commentaire')).toBe('ok');
    expect(corps.has('masqueCorrige')).toBe(false);
    req.flush({});
  });

  it('joint le masque corrigé pour CORRIGER', () => {
    const masque = new File(['png'], 'masque.png', { type: 'image/png' });
    service.decider('r1', 'CORRIGER', 0, null, masque).subscribe();
    const corps = http.expectOne('/api/v1/reviews/r1/decision').request.body as FormData;
    expect((corps.get('masqueCorrige') as File).name).toBe('masque.png');
    expect(corps.has('commentaire')).toBe(false);
  });

  it("récupère l'historique et le masque validé", () => {
    service.historique('r1').subscribe();
    http.expectOne('/api/v1/reviews/r1/historique').flush([]);
    service.masqueValide('r1').subscribe();
    expect(http.expectOne('/api/v1/reviews/r1/masque-valide').request.responseType).toBe('blob');
  });
});
