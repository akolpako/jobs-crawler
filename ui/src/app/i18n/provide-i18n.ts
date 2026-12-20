import { HttpClient } from '@angular/common/http';
import { EnvironmentProviders, inject, provideAppInitializer } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Settings } from '../api/settings';
import { OnboardingGate } from '../onboarding/onboarding-gate';
import { I18n } from './i18n';

/**
 * The app is drawn only once the language of the settings is loaded, so English does not flash first. A database that
 * still waits for Onboarding has no settings, so they are not asked for: the answer would be a 404, which the browser
 * logs.
 */
export function provideI18n(): EnvironmentProviders {
  return provideAppInitializer(() => {
    const settings = settingsOnceWritten(inject(OnboardingGate), inject(HttpClient));
    return inject(I18n).follow(settings);
  });
}

/** Nothing before Onboarding has ended; the settings are read as well when the server does not say whether it has. */
async function settingsOnceWritten(
  gate: OnboardingGate,
  http: HttpClient,
): Promise<{ readonly language?: unknown }> {
  const needed = await gate.read().then(
    (status) => status.needed,
    () => false,
  );
  return needed ? {} : firstValueFrom(http.get<Settings>('/api/settings'));
}
