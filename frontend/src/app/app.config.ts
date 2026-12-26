import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { intercepteurJeton } from './auth/jwt.interceptor';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    // withFetch() : le navigateur utilise l'API fetch plutôt que
    // XMLHttpRequest. withInterceptors : chaque requête reçoit l'en-tête
    // Authorization quand un jeton est rangé (ADR 0002 et ADR 0003).
    provideHttpClient(withFetch(), withInterceptors([intercepteurJeton])),
  ],
};
