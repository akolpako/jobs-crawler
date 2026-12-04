import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import {
  provideRouter,
  TitleStrategy,
  withComponentInputBinding,
  withNavigationErrorHandler,
} from '@angular/router';
import { routes } from './app.routes';
import { provideI18n } from './i18n/provide-i18n';
import { LanguageTitleStrategy } from './routing/page-title';
import { reloadOnMissingChunk } from './routing/stale-build';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(),
    provideI18n(),
    provideRouter(
      routes,
      withComponentInputBinding(),
      withNavigationErrorHandler(reloadOnMissingChunk),
    ),
    { provide: TitleStrategy, useExisting: LanguageTitleStrategy },
  ],
};
