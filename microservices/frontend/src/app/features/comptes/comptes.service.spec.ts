import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ComptesService } from './comptes.service';

describe('ComptesService', () => {
  let service: ComptesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(ComptesService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste les comptes avec pagination et tri', () => {
    service.lister(2, 10).subscribe();
    const req = http.expectOne((r) => r.url === '/api/v1/users');
    expect(req.request.params.get('page')).toBe('2');
    expect(req.request.params.get('size')).toBe('10');
    expect(req.request.params.get('sort')).toBe('dateCreation,desc');
    req.flush({ content: [], page: { size: 10, number: 2, totalElements: 0, totalPages: 0 } });
  });

  it('crée un compte avec POST', () => {
    const compte = { email: 'r@medvision.ma', nomAffiche: 'Dr R', motDePasse: 'motdepasse1', roles: ['RADIOLOGUE' as const] };
    service.creer(compte).subscribe();
    const req = http.expectOne('/api/v1/users');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(compte);
    req.flush({});
  });

  it('change le statut avec PATCH /{id}/statut', () => {
    service.changerStatut('u1', false).subscribe();
    const req = http.expectOne('/api/v1/users/u1/statut');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ actif: false });
    req.flush({});
  });

  it('change les rôles avec PUT /{id}/roles', () => {
    service.changerRoles('u1', ['ADMIN', 'RADIOLOGUE']).subscribe();
    const req = http.expectOne('/api/v1/users/u1/roles');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ roles: ['ADMIN', 'RADIOLOGUE'] });
    req.flush({});
  });
});
