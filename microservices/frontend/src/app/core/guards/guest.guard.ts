import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/** La page de connexion n'a pas de sens si l'on est déjà connecté. */
export const guestGuard: CanActivateFn = () =>
  inject(AuthService).estConnecte() ? inject(Router).createUrlTree(['/tableau-de-bord']) : true;
