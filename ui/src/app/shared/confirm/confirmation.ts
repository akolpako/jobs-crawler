import { computed, Service, signal } from '@angular/core';
import { Question } from './question';

interface Pending {
  readonly question: Question;
  readonly answer: (yes: boolean) => void;
}

/**
 * Asks the one question the app shows at a time; the shell renders it with `app-confirm`. A new question while one is
 * open answers the open one with Cancel, so every caller hears back.
 */
@Service()
export class Confirmation {
  private readonly pending = signal<Pending | null>(null);

  /** The open question; `null` when none is. */
  readonly question = computed(() => this.pending()?.question ?? null);

  /** `true` when the user went ahead, `false` on Cancel or `Esc`. */
  ask(question: Question): Promise<boolean> {
    this.pending()?.answer(false);
    return new Promise((resolve) => {
      const pending: Pending = {
        question,
        answer: (yes) => {
          if (this.pending() === pending) this.pending.set(null);
          resolve(yes);
        },
      };
      this.pending.set(pending);
    });
  }

  answer(yes: boolean): void {
    this.pending()?.answer(yes);
  }
}
