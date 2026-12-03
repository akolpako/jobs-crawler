import { Component, computed, input } from '@angular/core';

export type StatusKind = 'ok' | 'fail' | 'warn' | 'run' | 'idle';

const WORDS: Record<StatusKind, string> = {
  ok: 'Succeeded',
  fail: 'Failed',
  warn: 'Finished with a problem',
  run: 'Running',
  idle: 'Did not run',
};

/** A ring with its own glyph per state, so the state is never colour alone; the word is in `title` and for readers. */
@Component({
  selector: 'app-status-icon',
  template: `
    <span class="st" [class]="kind()" [title]="text()">
      <svg viewBox="0 0 12 12" aria-hidden="true">
        @switch (kind()) {
          @case ('ok') {
            <path d="M2.6 6.4 5 8.8l4.4-5" />
          }
          @case ('fail') {
            <path d="M3.5 3.5l5 5M8.5 3.5l-5 5" />
          }
          @case ('warn') {
            <path d="M6 3v3.6M6 8.7v.1" />
          }
          @case ('run') {
            <path d="M6 3.2V6l1.9 1.2" />
          }
          @default {
            <path d="M3.5 6h5" />
          }
        }
      </svg>
      <span class="sr-only">{{ text() }}</span>
    </span>
  `,
  styles: `
    :host {
      display: inline-flex;
    }
    .st {
      display: inline-grid;
      place-items: center;
      width: 18px;
      height: 18px;
      flex: none;
      border-radius: 50%;
      border: 1.5px solid currentColor;
    }
    svg {
      width: 10px;
      height: 10px;
      fill: none;
      stroke: currentColor;
      stroke-width: 2.5;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
    .ok {
      color: var(--ok);
    }
    .fail {
      color: var(--red);
    }
    .warn {
      color: var(--minus);
    }
    .run {
      color: var(--accent);
      border-style: dashed;
    }
    .idle {
      color: var(--faint);
    }
  `,
})
export class StatusIcon {
  readonly kind = input.required<StatusKind>();
  /** Replaces the default word of the state. */
  readonly label = input<string>();

  protected readonly text = computed(() => this.label() ?? WORDS[this.kind()]);
}
