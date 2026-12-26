import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { ApiError } from '../models/api-error';
import { NotificationService } from '../notifications/notification.service';

/**
 * Transforme toute erreur HTTP en ApiError (format unique pour les composants).
 * Les erreurs techniques (serveur injoignable, 5xx) sont aussi signalées par une notification ;
 * les erreurs métier (400, 401, 409, 423...) sont affichées par la page concernée.
 */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const notifications = inject(NotificationService);

  return next(req).pipe(
    catchError((erreur: unknown) => {
      if (!(erreur instanceof HttpErrorResponse)) {
        return throwError(() => erreur);
      }
      const apiError = versApiError(erreur);
      if (apiError.status === 0 || apiError.status >= 500) {
        notifications.erreur(apiError.title, apiError.detail);
      }
      return throwError(() => apiError);
    }),
  );
};

export function versApiError(erreur: HttpErrorResponse): ApiError {
  if (erreur.status === 0) {
    return {
      status: 0,
      title: 'Serveur injoignable',
      detail: 'Vérifiez votre connexion ou réessayez dans un instant.',
      fieldErrors: {},
      extras: {},
    };
  }
  const corps = (typeof erreur.error === 'object' && erreur.error !== null ? erreur.error : {}) as Record<string, unknown>;
  const { title, detail, status, type, instance, erreurs, ...extras } = corps;
  return {
    status: erreur.status,
    title: typeof title === 'string' ? title : messageParDefaut(erreur.status),
    detail: typeof detail === 'string' ? detail : 'Une erreur est survenue.',
    fieldErrors: (erreurs as Record<string, string> | undefined) ?? {},
    extras,
  };
}

function messageParDefaut(status: number): string {
  if (status === 401) return 'Session expirée';
  if (status === 403) return 'Accès refusé';
  if (status === 404) return 'Introuvable';
  if (status >= 500) return 'Erreur du serveur';
  return 'Requête refusée';
}
