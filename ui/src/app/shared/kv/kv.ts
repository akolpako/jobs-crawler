import { Component, input } from '@angular/core';
import { Chip, ChipText } from '../chip/chip';
import { Pill, PillTone } from '../pill/pill';
import { Tip } from '../tip/tip';

export interface KvPair {
  readonly label: string;
  readonly value: string | number;
  /** A tooltip of the label, such as the key of a mark named in words. */
  readonly hint?: string;
  /** Badges shown instead of the value, such as the marks of a vacancy; `value` then says the same in words. */
  readonly chips?: readonly ChipText[];
  /** A status tag before the value, such as `Interview`; the value then follows it in grey (`since 12 Nov`). */
  readonly pill?: { readonly text: string; readonly tone: PillTone };
  /** The value in grey: a missing one, such as `not recorded`. */
  readonly faint?: boolean;
  /** The value links here, in a new tab; the address is its tooltip. */
  readonly href?: string;
}

/** Details as label and value. */
@Component({
  selector: 'app-kv',
  imports: [Tip, Chip, Pill],
  template: `
    <dl class="kv">
      @for (pair of pairs(); track pair.label) {
        <dt>
          @if (pair.hint) {
            <span [appTip]="pair.hint" tipReach>{{ pair.label }}</span>
          } @else {
            {{ pair.label }}
          }
        </dt>
        @if (pair.chips; as chips) {
          <dd class="chips">
            @for (chip of chips; track $index) {
              <app-chip [kind]="chip.kind" [text]="chip.text" [hint]="chip.hint" />
            }
          </dd>
        } @else if (pair.pill; as pill) {
          <dd>
            <app-pill [text]="pill.text" [tone]="pill.tone" />
            @if (pair.value !== '') {
              <span class="faint">{{ ' ' + pair.value }}</span>
            }
          </dd>
        } @else if (pair.href; as href) {
          <dd>
            <a [href]="href" [appTip]="href" target="_blank" rel="noopener noreferrer"
              >{{ pair.value }} ↗</a
            >
          </dd>
        } @else {
          <dd [class.faint]="pair.faint">{{ pair.value }}</dd>
        }
      }
    </dl>
  `,
  styles: `
    .kv {
      display: grid;
      grid-template-columns: 104px minmax(0, 1fr);
      gap: 8px 12px;
      margin: 0;
      font-size: var(--t-body);
    }
    dt {
      color: var(--muted);
    }
    dd {
      margin: 0;
      min-width: 0;
      font-weight: 500;
      overflow-wrap: anywhere;
    }
    .faint {
      color: var(--faint);
      font-weight: 400;
    }
    a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    dd.chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
  `,
})
export class Kv {
  readonly pairs = input.required<readonly KvPair[]>();
}
