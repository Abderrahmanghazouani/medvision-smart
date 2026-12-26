import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role } from '../auth/auth.models';
import { AuthService } from '../auth/auth.service';

/**
 * Page réservée à certains rôles, déclarés dans la route : data: { roles: ['ADMIN'] }.
 * C'est un confort d'interface : la vraie protection est faite par la Gateway et les services.
 */
export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const rolesAutorises = (route.data['roles'] as Role[] | undefined) ?? [];
  const autorise = rolesAutorises.length === 0 || rolesAutorises.some((r) => auth.roles().includes(r));
  return autorise ? true : inject(Router).createUrlTree(['/tableau-de-bord']);
};
