import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SegmentationService } from './segmentation.service';

describe('SegmentationService', () => {
  let service: SegmentationService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(SegmentationService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lance une segmentation avec examId et modèle', () => {
    service.lancer('e1', 'segformer').subscribe();
    const req = http.expectOne('/api/v1/segmentations');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ examId: 'e1', modele: 'segformer' });
    req.flush({ segmentationId: 's1', statut: 'TERMINEE', latenceMs: 812, surfacePx: 5400 });
  });

  it("liste les segmentations d'un examen", () => {
    service.parExamen('e1').subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/segmentations');
    expect(req.request.params.get('examId')).toBe('e1');
    req.flush([]);
  });

  it('récupère le masque en Blob', () => {
    service.masque('s1').subscribe();
    const req = http.expectOne('/api/v1/segmentations/s1/mask');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['png']));
  });

  it('récupère les statistiques du tableau de bord', () => {
    let nb = -1;
    service.stats().subscribe((s) => (nb = s.nb));
    const req = http.expectOne('/api/v1/segmentations/stats');
    expect(req.request.method).toBe('GET');
    req.flush({ nb: 3, latenceMoyenneParModeleMs: { segformer: 2400 }, diceIaHumainMoyen: null });
    expect(nb).toBe(3);
  });
});

describe('libelleModele', () => {
  it('donne le libellé quelle que soit la casse', async () => {
    const { libelleModele } = await import('./segmentation.models');
    expect(libelleModele('SEGFORMER')).toBe('SegFormer');
    expect(libelleModele('unetpp')).toBe('U-Net++');
    expect(libelleModele(null)).toBe('');
  });
});
