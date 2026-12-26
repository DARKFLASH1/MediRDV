import { provideHttpClient, withFetch } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter } from '@angular/router';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    // withFetch() : le navigateur utilise l'API fetch plutôt que XMLHttpRequest,
    // plus moderne et compatible avec les intercepteurs.
    provideHttpClient(withFetch()),
  ],
};
