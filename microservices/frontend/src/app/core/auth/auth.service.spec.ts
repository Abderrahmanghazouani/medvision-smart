import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from '../interceptors/auth.interceptor';
import { Utilisateur } from './auth.models';
import { AuthService } from './auth.service';

const UTILISATEUR: Utilisateur = {
  id: 'u1', email: 'radio@medvision.ma', nomAffiche: 'Dr Radio', actif: true,
  roles: ['RADIOLOGUE'], dateCreation: '2026-12-01T10:00:00Z', derniereConnexion: null,
};
const jetons = (acces: string) => ({ accessToken: acces, refreshToken: `refresh-${acces}`, expiresIn: 900, roles: ['RADIOLOGUE'] });

describe('AuthService et authInterceptor', () => {
  let auth: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'login', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function seConnecter(): void {
    auth.login({ email: 'radio@medvision.ma', motDePasse: 'x' }).subscribe();
    http.expectOne('/api/v1/auth/login').flush(jetons('A1'));
    http.expectOne('/api/v1/auth/me').flush(UTILISATEUR);
  }

  it('connecte, garde le JWT en mémoire et charge le profil', () => {
    seConnecter();
    expect(auth.estConnecte()).toBe(true);
    expect(auth.utilisateur()?.nomAffiche).toBe('Dr Radio');
    expect(auth.roles()).toEqual(['RADIOLOGUE']);
    expect(auth.estAdmin()).toBe(false);
    expect(sessionStorage.getItem('medvision.refreshToken')).toBe('refresh-A1');
  });

  it("n'envoie pas de JWT sur /auth/login mais l'envoie ensuite", () => {
    auth.login({ email: 'a@b.c', motDePasse: 'x' }).subscribe();
    const login = http.expectOne('/api/v1/auth/login');
    expect(login.request.headers.has('Authorization')).toBe(false);
    login.flush(jetons('A1'));
    const me = http.expectOne('/api/v1/auth/me');
    expect(me.request.headers.get('Authorization')).toBe('Bearer A1');
    me.flush(UTILISATEUR);
  });

  it('sur un 401, rafraîchit une seule fois et rejoue la requête', () => {
    seConnecter();
    auth.chargerProfil().subscribe();
    http.expectOne('/api/v1/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });

    const refresh = http.expectOne('/api/v1/auth/refresh');
    expect(refresh.request.body).toEqual({ refreshToken: 'refresh-A1' });
    refresh.flush(jetons('A2'));

    const rejouee = http.expectOne('/api/v1/auth/me');
    expect(rejouee.request.headers.get('Authorization')).toBe('Bearer A2');
    rejouee.flush(UTILISATEUR);
    expect(sessionStorage.getItem('medvision.refreshToken')).toBe('refresh-A2');
  });

  it('déconnecte si le rafraîchissement échoue', () => {
    seConnecter();
    auth.chargerProfil().subscribe({ error: () => undefined });
    http.expectOne('/api/v1/auth/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    http.expectOne('/api/v1/auth/refresh').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(auth.estConnecte()).toBe(false);
    expect(auth.utilisateur()).toBeNull();
    expect(sessionStorage.getItem('medvision.refreshToken')).toBeNull();
  });

  it('restaurerSession ne fait aucun appel sans jeton de rafraîchissement', () => {
    let fini = false;
    auth.restaurerSession().subscribe({ complete: () => (fini = true) });
    expect(fini).toBe(true);
    expect(auth.estConnecte()).toBe(false);
  });
});
