import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { finalize, map, Observable, of, shareReplay, switchMap, tap, catchError } from 'rxjs';
import { API_BASE_URL } from '../config/api.config';
import { LoginRequest, Role, TokenResponse, Utilisateur } from './auth.models';

const CLE_REFRESH = 'medvision.refreshToken';

/**
 * État d'authentification de l'application (Signals).
 * - Le JWT d'accès reste en MÉMOIRE (jamais dans le stockage du navigateur).
 * - Le jeton de rafraîchissement est en sessionStorage : il disparaît à la
 *   fermeture de l'onglet. Compromis lié au contrat actuel du backend, qui le
 *   renvoie dans le corps de la réponse (et non dans un cookie HttpOnly).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly baseUrl = inject(API_BASE_URL);

  private readonly jetonAcces = signal<string | null>(null);
  private readonly utilisateurCourant = signal<Utilisateur | null>(null);
  private rafraichissementEnCours: Observable<string> | null = null;

  /** Lecture seule pour le reste de l'application. */
  readonly utilisateur = this.utilisateurCourant.asReadonly();
  readonly estConnecte = computed(() => this.jetonAcces() !== null);
  readonly roles = computed<Role[]>(() => this.utilisateurCourant()?.roles ?? []);
  readonly estAdmin = computed(() => this.roles().includes('ADMIN'));

  get accessToken(): string | null {
    return this.jetonAcces();
  }

  /** Connexion, puis chargement du profil. */
  login(demande: LoginRequest): Observable<Utilisateur> {
    return this.http.post<TokenResponse>(`${this.baseUrl}/auth/login`, demande).pipe(
      tap((jetons) => this.enregistrer(jetons)),
      switchMap(() => this.chargerProfil()),
    );
  }

  /**
   * Renouvelle les jetons. Si plusieurs requêtes reçoivent un 401 en même temps,
   * un seul appel /refresh est fait et partagé (shareReplay).
   */
  refresh(): Observable<string> {
    const refreshToken = sessionStorage.getItem(CLE_REFRESH);
    if (!refreshToken) {
      return new Observable<string>((s) => s.error(new Error('Aucun jeton de rafraîchissement')));
    }
    if (!this.rafraichissementEnCours) {
      this.rafraichissementEnCours = this.http
        .post<TokenResponse>(`${this.baseUrl}/auth/refresh`, { refreshToken })
        .pipe(
          tap((jetons) => this.enregistrer(jetons)),
          map((jetons) => jetons.accessToken),
          finalize(() => (this.rafraichissementEnCours = null)),
          shareReplay(1),
        );
    }
    return this.rafraichissementEnCours;
  }

  chargerProfil(): Observable<Utilisateur> {
    return this.http
      .get<Utilisateur>(`${this.baseUrl}/auth/me`)
      .pipe(tap((u) => this.utilisateurCourant.set(u)));
  }

  /** Au démarrage : reprend la session de l'onglet si un jeton de rafraîchissement existe. */
  restaurerSession(): Observable<unknown> {
    if (!sessionStorage.getItem(CLE_REFRESH)) {
      return of(null);
    }
    return this.refresh().pipe(
      switchMap(() => this.chargerProfil()),
      catchError(() => {
        this.effacer();
        return of(null);
      }),
    );
  }

  logout(): void {
    this.effacer();
    void this.router.navigate(['/login']);
  }

  private enregistrer(jetons: TokenResponse): void {
    this.jetonAcces.set(jetons.accessToken);
    sessionStorage.setItem(CLE_REFRESH, jetons.refreshToken);
  }

  private effacer(): void {
    this.jetonAcces.set(null);
    this.utilisateurCourant.set(null);
    sessionStorage.removeItem(CLE_REFRESH);
  }
}
