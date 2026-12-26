import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/** Page réservée aux utilisateurs connectés ; sinon redirection vers /login. */
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  return auth.estConnecte()
    ? true
    : inject(Router).createUrlTree(['/login'], { queryParams: { retour: state.url } });
};
