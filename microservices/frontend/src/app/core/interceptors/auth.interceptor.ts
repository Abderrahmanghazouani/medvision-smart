import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';

/** Routes qui ne doivent jamais porter de JWT ni déclencher un rafraîchissement. */
const ROUTES_PUBLIQUES = ['/auth/login', '/auth/refresh'];

const avecJeton = (req: HttpRequest<unknown>, jeton: string) =>
  req.clone({ setHeaders: { Authorization: `Bearer ${jeton}` } });

/**
 * 1. Ajoute « Authorization: Bearer <JWT> » à chaque appel de l'API.
 * 2. Sur un 401 (JWT expiré), tente UNE fois /auth/refresh puis rejoue la requête.
 * 3. Si le rafraîchissement échoue, déconnecte l'utilisateur.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const publique = ROUTES_PUBLIQUES.some((route) => req.url.includes(route));
  const jeton = auth.accessToken;
  const requete = jeton && !publique ? avecJeton(req, jeton) : req;

  return next(requete).pipe(
    catchError((erreur: unknown) => {
      if (!(erreur instanceof HttpErrorResponse) || erreur.status !== 401 || publique) {
        return throwError(() => erreur);
      }
      return auth.refresh().pipe(
        switchMap((nouveauJeton) => next(avecJeton(req, nouveauJeton))),
        catchError((erreurRefresh: unknown) => {
          auth.logout();
          return throwError(() => erreurRefresh);
        }),
      );
    }),
  );
};
