import { effect, Service, signal } from '@angular/core';

const KEY = 'jobs.vacancyText.english';

function stored(): boolean {
  try {
    return globalThis.localStorage?.getItem(KEY) !== 'false';
  } catch {
    return true;
  }
}

/**
 * Whether vacancy texts show the agent's English translation, where there is one, or the original. One choice for the
 * whole app, remembered in this browser; English until the user picks the original.
 */
@Service()
export class TextLanguage {
  readonly english = signal(stored());

  constructor() {
    effect(() => {
      const english = this.english();
      try {
        globalThis.localStorage?.setItem(KEY, String(english));
      } catch {
        // Storage blocked: the choice lasts for this visit only.
      }
    });
  }
}
