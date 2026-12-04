import { effect, Service, signal } from '@angular/core';

/** The key of the time when every translation was English; kept, so the choice the user made stays. */
const KEY = 'jobs.vacancyText.english';

function stored(): boolean {
  try {
    return globalThis.localStorage?.getItem(KEY) !== 'false';
  } catch {
    return true;
  }
}

/**
 * Whether vacancy texts show the agent's translation, where there is one, or the original. One choice for the whole
 * app, remembered in this browser; the translation until the user picks the original.
 */
@Service()
export class TextLanguage {
  readonly translated = signal(stored());

  constructor() {
    effect(() => {
      const translated = this.translated();
      try {
        globalThis.localStorage?.setItem(KEY, String(translated));
      } catch {
        // Storage blocked: the choice lasts for this visit only.
      }
    });
  }
}
