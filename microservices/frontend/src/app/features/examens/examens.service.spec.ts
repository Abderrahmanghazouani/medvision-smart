import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ExamensService } from './examens.service';

describe('ExamensService', () => {
  let service: ExamensService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ExamensService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste avec pagination et sans filtre vide', () => {
    service.lister({ jeuDonnees: 'BUSI', statut: null }, 1, 10).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/exams');
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('jeuDonnees')).toBe('BUSI');
    expect(req.request.params.has('statut')).toBe(false);
    req.flush({ content: [], page: 1, size: 10, totalElements: 0 });
  });

  it('téléverse en multipart : partie image + partie metadonnees en JSON', async () => {
    const image = new File(['png'], 'scan.png', { type: 'image/png' });
    const meta = { jeuDonnees: 'BUSI' as const, modalite: 'ECHOGRAPHIE' as const, dateExamen: null, commentaire: null, metadonnees: { site: 'sein gauche' } };
    service.televerser(image, meta).subscribe();

    const req = http.expectOne('/api/v1/exams');
    expect(req.request.method).toBe('POST');
    const corps = req.request.body as FormData;
    expect((corps.get('image') as File).name).toBe('scan.png');
    const partie = corps.get('metadonnees') as Blob;
    expect(partie.type).toBe('application/json');
    expect(JSON.parse(await partie.text())).toEqual(meta);
    req.flush({});
  });

  it("récupère l'image en Blob (pour envoyer le JWT)", () => {
    service.image('e1').subscribe();
    const req = http.expectOne('/api/v1/exams/e1/image');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['x']));
  });

  it('supprime avec DELETE', () => {
    service.supprimer('e1').subscribe();
    expect(http.expectOne('/api/v1/exams/e1').request.method).toBe('DELETE');
  });
});
