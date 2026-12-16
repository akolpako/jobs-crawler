import { booleanAttribute, Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

export type StatusKind = 'ok' | 'fail' | 'warn' | 'run' | 'idle';
/** A state, or a fact told for information only. */
export type IconKind = StatusKind | 'info';

/**
 * A ring with its own glyph per state, so the state is never colour alone; the word is in its bubble and for readers.
 * With `reach` the keyboard opens the bubble too. The long hand of the `run` clock turns: what it marks is going.
 */
@Component({
  selector: 'app-status-icon',
  imports: [Tip],
  template: `
    <span class="st" [class]="kind()" [appTip]="text()" tipSilent [tipReach]="reach()">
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
            <path d="M6 6l1.9 1.2" />
            <path class="hand" d="M6 6V3.2" />
          }
          @case ('info') {
            <path d="M6 5.4v3.2M6 3.3v.1" />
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
    @media (prefers-reduced-motion: no-preference) {
      .hand {
        transform-origin: 6px 6px;
        animation: turn 4s linear infinite;
      }
      @keyframes turn {
        to {
          transform: rotate(1turn);
        }
      }
    }
    .idle {
      color: var(--faint);
    }
    .info {
      color: var(--muted);
    }
  `,
})
export class StatusIcon {
  private readonly t = inject(I18n).t;
  readonly kind = input.required<IconKind>();
  /** Replaces the default word of the state. */
  readonly label = input<string>();
  /** The keyboard reaches the icon and opens its bubble. */
  readonly reach = input(false, { transform: booleanAttribute });

  protected readonly text = computed(() => this.label() ?? this.t().shared.statusIcon[this.kind()]);
}
