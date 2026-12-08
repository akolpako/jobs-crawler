import { Component, computed, DestroyRef, inject, input, signal } from '@angular/core';
import { Language } from '../i18n/language';

/** A greeting in its own language, which picks its face: a latin word keeps Host Grotesk on a Russian page. */
export interface Greeting {
  readonly word: string;
  readonly lang: string;
}

/** The words the greeting turns through, the words sites and people here write; not translated. */
export const TURN: readonly Greeting[] = [
  { word: 'Hello', lang: 'en' },
  { word: 'Grüezi', lang: 'de-CH' },
  { word: 'Bonjour', lang: 'fr' },
  { word: 'Ciao', lang: 'it' },
  { word: 'Allegra', lang: 'rm' },
];

/** The greeting the turn comes to rest on: that of the language. */
export const OWN_GREETING: Readonly<Record<Language, Greeting>> = {
  en: { word: 'Hello', lang: 'en' },
  de: { word: 'Hallo', lang: 'de' },
  ru: { word: 'Привет', lang: 'ru' },
};

function shown(greeting: Greeting, motion: '' | 'in' | 'out') {
  return { ...greeting, key: greeting.word, motion };
}

/** How long a word stands, and how many words show before the last one. */
export const GREETING_STEP_MS = 800;
export const GREETING_WORDS = 4;

/**
 * The large greeting of page 1. It turns through four words and comes to rest on the greeting of the language,
 * counted from the load of the page (`performance.now()`), so the last word is in place 3.6 s after it whatever the
 * timers did: under the 5 s after which WCAG 2.2.2 asks for a way to pause it. A screen reader reads the heading
 * around it, never the word.
 */
@Component({
  selector: 'app-greeting',
  template: `
    @for (shown of words(); track shown.key) {
      <span [attr.lang]="shown.lang" [class]="shown.motion">{{ shown.word }}</span>
    }
  `,
  styles: `
    :host {
      position: relative;
      display: block;
      height: 64px;
      min-width: 240px;
      overflow: hidden;
    }
    span {
      position: absolute;
      left: 0;
      top: 0;
      font-size: 48px;
      line-height: 64px;
      font-weight: 500;
      white-space: nowrap;
    }
    span:not(:lang(ru)) {
      font-family: 'Host Grotesk', ui-sans-serif, system-ui, sans-serif;
    }
    :host-context([data-motion='on']) .in {
      animation: up-in 0.4s var(--ease) both;
    }
    :host-context([data-motion='on']) .out {
      animation: up-out 0.3s var(--ease) both;
    }
    .out {
      opacity: 0;
    }
    @keyframes up-in {
      from {
        opacity: 0;
        transform: translateY(60%);
      }
    }
    @keyframes up-out {
      from {
        opacity: 1;
      }
      to {
        opacity: 0;
        transform: translateY(-60%);
      }
    }
    @media (max-width: 640px) {
      :host {
        min-width: 0;
        flex: 1;
      }
      span {
        font-size: 40px;
      }
    }
  `,
})
export class GreetingWord {
  readonly language = input.required<Language>();
  /** The greeting stands still from the first frame: no motion, or the turn already ran or was cut short. */
  readonly still = input(false);

  /** The index of the word shown while the turn runs; {@link GREETING_WORDS} once it rests. */
  private readonly at = signal(GreetingWord.now());

  private readonly turn = computed(() => {
    const last = OWN_GREETING[this.language()].word;
    return TURN.filter((greeting) => greeting.word !== last).slice(0, GREETING_WORDS);
  });

  /** The word shown and, while the turn runs, the one before it going out. */
  protected readonly words = computed(() => {
    const at = this.at();
    const own = OWN_GREETING[this.language()];
    if (this.still() || at > GREETING_WORDS) return [shown(own, '')];
    const turn = this.turn();
    if (at === 0) return [shown(turn[0], '')];
    const out = { ...shown(turn[at - 1], 'out'), key: `out-${turn[at - 1].word}` };
    return [out, shown(at === GREETING_WORDS ? own : turn[at], 'in')];
  });

  constructor() {
    if (this.at() > GREETING_WORDS) return;
    const timer = setInterval(() => {
      const now = GreetingWord.now();
      if (now !== this.at()) this.at.set(now);
      if (now > GREETING_WORDS) clearInterval(timer);
    }, 50);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  /** The step of the turn by the time since the page loaded; past the last word it stays one more. */
  private static now(): number {
    return Math.min(GREETING_WORDS + 1, Math.floor(performance.now() / GREETING_STEP_MS));
  }
}
