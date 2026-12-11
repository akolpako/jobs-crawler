import { effect, Service, signal } from '@angular/core';

const HINTS_KEY = 'jobs.hints.open';
const KEYS_KEY = 'jobs.keyHints.shown';

function read(key: string): string | null {
  try {
    return globalThis.localStorage?.getItem(key) ?? null;
  } catch {
    return null;
  }
}

function write(key: string, value: string): void {
  try {
    globalThis.localStorage?.setItem(key, value);
  } catch {
    // Storage blocked: the choice lasts for this visit only.
  }
}

function storedIds(): readonly string[] {
  try {
    const parsed: unknown = JSON.parse(read(HINTS_KEY) ?? '[]');
    return Array.isArray(parsed) ? parsed.filter((id): id is string => typeof id === 'string') : [];
  } catch {
    return [];
  }
}

/**
 * Which help the user opened: the stage hints, each on its own, and the key strip, one choice for the whole app.
 * Remembered in this browser; everything is folded until the user opens it.
 */
@Service()
export class HelpState {
  /** Ids of the open stage hints, such as `review`. */
  readonly openHints = signal<readonly string[]>(storedIds());
  readonly keysShown = signal(read(KEYS_KEY) === 'true');

  constructor() {
    effect(() => write(HINTS_KEY, JSON.stringify(this.openHints())));
    effect(() => write(KEYS_KEY, String(this.keysShown())));
  }

  setHintOpen(id: string, open: boolean): void {
    this.openHints.update((ids) => {
      const rest = ids.filter((other) => other !== id);
      return open ? [...rest, id] : rest;
    });
  }
}
