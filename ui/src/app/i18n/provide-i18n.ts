import { HttpClient } from '@angular/common/http';
import { EnvironmentProviders, inject, provideAppInitializer } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Settings } from '../api/settings';
import { I18n } from './i18n';

/** The app is drawn only once the language of the settings is loaded, so English does not flash first. */
export function provideI18n(): EnvironmentProviders {
  return provideAppInitializer(() => {
    const settings = firstValueFrom(inject(HttpClient).get<Settings>('/api/settings'));
    return inject(I18n).follow(settings);
  });
}
