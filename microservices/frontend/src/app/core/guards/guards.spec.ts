import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { signal } from '@angular/core';
import { Role } from '../auth/auth.models';
import { AuthService } from '../auth/auth.service';
import { authGuard } from './auth.guard';
import { roleGuard } from './role.guard';

describe('Gardes de route', () => {
  const connecte = signal(false);
  const roles = signal<Role[]>([]);

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { estConnecte: connecte, roles } },
      ],
    });
  });

  const etat = (url: string) => ({ url }) as RouterStateSnapshot;
  const routeAvec = (data: Record<string, unknown>) => ({ data }) as unknown as ActivatedRouteSnapshot;
  const executer = (garde: typeof authGuard, route: ActivatedRouteSnapshot, url = '/examens') =>
    TestBed.runInInjectionContext(() => garde(route, etat(url)));
  const enUrl = (resultat: unknown) => TestBed.inject(Router).serializeUrl(resultat as UrlTree);

  it('authGuard redirige vers /login avec l\'adresse de retour', () => {
    connecte.set(false);
    expect(enUrl(executer(authGuard, routeAvec({})))).toBe('/login?retour=%2Fexamens');
  });

  it('authGuard laisse passer un utilisateur connecté', () => {
    connecte.set(true);
    expect(executer(authGuard, routeAvec({}))).toBe(true);
  });

  it('roleGuard refuse un radiologue sur une page ADMIN', () => {
    roles.set(['RADIOLOGUE']);
    expect(enUrl(executer(roleGuard, routeAvec({ roles: ['ADMIN'] })))).toBe('/tableau-de-bord');
  });

  it('roleGuard accepte un administrateur', () => {
    roles.set(['ADMIN']);
    expect(executer(roleGuard, routeAvec({ roles: ['ADMIN'] }))).toBe(true);
  });
});
