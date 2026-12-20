import { Component, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { IconKind, StatusIcon } from '../../shared/status-icon/status-icon';
import { I18n } from '../../i18n/i18n';
import { StageAct } from '../../shell/stage/stage-view';
import { WriteControl } from '../../shared/writes';

/** Something that needs the user, and the one fix for it: a screen to go to or a run to start again. */
export interface AttentionItem {
  readonly status: IconKind;
  /** The word of the icon where the status's own would mislead, such as `Waiting` for a queue. */
  readonly label?: string;
  /** One sentence; an error the server sends stands in brackets at its end. */
  readonly text: string;
  /** The button, named after the fix; none when there is nothing to fix. */
  readonly fix?: string;
  readonly link?: string;
  readonly queryParams?: Readonly<Record<string, string>>;
  /** Pressing the button starts this instead of opening a screen. */
  readonly act?: StageAct;
}

/** The rows of Needs attention on the Digest: an icon, one sentence and a button named after the fix. */
@Component({
  selector: 'app-attention',
  imports: [StatusIcon, RouterLink, WriteControl],
  template: `
    @if (items().length > 0) {
      <ul class="attn">
        @for (item of items(); track $index) {
          <li>
            <app-status-icon [kind]="item.status" [label]="item.label" reach />
            <span class="text">{{ item.text }}</span>
            @if (item.fix && item.act; as act) {
              <button
                type="button"
                class="btn"
                [appWrite]="busy().includes(act)"
                (click)="acted.emit(act)"
              >
                {{ item.fix }}
              </button>
            } @else if (item.fix) {
              <a class="btn" [routerLink]="item.link" [queryParams]="item.queryParams ?? null">{{
                item.fix
              }}</a>
            }
          </li>
        }
      </ul>
    } @else {
      <p class="none">{{ t().digest.nothingNeedsYou }}</p>
    }
  `,
  styles: `
    .attn {
      display: grid;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    li {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 10px;
      align-items: center;
      padding: 6px 4px;
      border-top: 1px solid var(--line);
      font-size: var(--t-body);
    }
    li:first-child {
      border-top: 0;
    }
    /* An error of the server may hold a word longer than the row, such as the name of a class. */
    .text {
      overflow-wrap: anywhere;
    }
    .btn {
      justify-self: end;
      white-space: nowrap;
    }
    .none {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    @media (max-width: 899px) {
      li {
        padding: 8px 0;
      }
    }
  `,
})
export class AttentionList {
  protected readonly t = inject(I18n).t;
  readonly items = input.required<readonly AttentionItem[]>();
  /** The acts that are being sent; the buttons of their rows are busy. */
  readonly busy = input<readonly StageAct[]>([]);
  /** The button of a row that starts a run again was pressed. */
  readonly acted = output<StageAct>();
}
