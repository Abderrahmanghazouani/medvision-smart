import { InjectionToken } from '@angular/core';
import { environment } from '../../../environments/environment';

/** Adresse de base de l'API (toujours la Gateway). Jamais d'URL écrite dans un composant. */
export const API_BASE_URL = new InjectionToken<string>('API_BASE_URL', {
  providedIn: 'root',
  factory: () => environment.apiBaseUrl,
});
