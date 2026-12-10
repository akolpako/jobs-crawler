import { effect, Service, signal } from '@angular/core';

const HINTS_KEY = 'jobs.hints.collapsed';
const KEYS_KEY = 'jobs.keyHints.hidden';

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
 * Which help the user folded away: the stage hints, each on its own, and the key strip, one choice for the whole app.
 * Remembered in this browser; everything is open until the user folds it.
 */
@Service()
export class HelpState {
  /** Ids of the folded stage hints, such as `review`. */
  readonly collapsedHints = signal<readonly string[]>(storedIds());
  readonly keysHidden = signal(read(KEYS_KEY) === 'true');

  constructor() {
    effect(() => write(HINTS_KEY, JSON.stringify(this.collapsedHints())));
    effect(() => write(KEYS_KEY, String(this.keysHidden())));
  }

  setHintCollapsed(id: string, collapsed: boolean): void {
    this.collapsedHints.update((ids) => {
      const rest = ids.filter((other) => other !== id);
      return collapsed ? [...rest, id] : rest;
    });
  }
}
