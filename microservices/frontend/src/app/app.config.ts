import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { ApplicationConfig, inject, LOCALE_ID, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding, withInMemoryScrolling } from '@angular/router';
import { routes } from './app.routes';
import { AuthService } from './core/auth/auth.service';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { errorInterceptor } from './core/interceptors/error.interceptor';

registerLocaleData(localeFr);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding(), withInMemoryScrolling({ scrollPositionRestoration: 'top' })),
    // Ordre important : errorInterceptor est le plus extérieur, donc authInterceptor
    // voit d'abord la vraie réponse 401 et peut tenter un rafraîchissement du jeton.
    provideHttpClient(withFetch(), withInterceptors([errorInterceptor, authInterceptor])),
    { provide: LOCALE_ID, useValue: 'fr' },
    // Au démarrage : si un refresh token existe, on restaure la session avant le premier écran.
    provideAppInitializer(() => inject(AuthService).restaurerSession()),
  ],
};
