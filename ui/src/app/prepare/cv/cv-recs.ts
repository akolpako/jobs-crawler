import { Component, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { More } from '../../shared/more/more';
import { Tip } from '../../shared/tip/tip';

/** A recommendation as it reads: what it is about, one sentence, and behind More only what the sentence leaves out. */
export interface RecView {
  /** The area or the kind, such as `Headline` or `Add if true`. */
  readonly about: string;
  /** A high priority carries a dot, not its colour alone. */
  readonly high: boolean;
  /** `Priority: high`, the bubble of the pill. */
  readonly priority: string;
  readonly sentence: string;
  /** Quotes of the CV or the vacancy, each under the name of where it is from. */
  readonly quotes: readonly { readonly from: string; readonly text: string }[];
  /** Further sentences: the problem and the rest of the advice; empty for none. */
  readonly rest: readonly string[];
}

/** The recommendations of the model on a CV: one pill and one sentence each, the quotes and the rest under More. */
@Component({
  selector: 'app-cv-recs',
  imports: [More, Tip],
  template: `
    <ol class="recs">
      @for (rec of recs(); track $index) {
        <li>
          <p>
            <span class="pill" [class.high]="rec.high" [appTip]="rec.priority" tipReach>
              @if (rec.high) {
                <span class="dot" aria-hidden="true"></span>
              }
              {{ rec.about }}</span
            >
            {{ rec.sentence }}
          </p>
          @if (rec.quotes.length + rec.rest.length > 0) {
            <app-more [label]="t().cv.advice.more">
              @for (quote of rec.quotes; track $index) {
                <q
                  ><span class="from">{{ quote.from }}</span
                  >{{ quote.text }}</q
                >
              }
              @for (line of rec.rest; track $index) {
                <p class="said">{{ line }}</p>
              }
            </app-more>
          }
        </li>
      }
    </ol>
  `,
  styles: `
    :host {
      display: block;
    }
    .recs {
      max-width: 76ch;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .recs > li {
      padding: 10px 0;
      border-top: 1px solid var(--line);
    }
    .recs > li:first-child {
      padding-top: 4px;
      border-top: 0;
    }
    p {
      margin: 0;
      overflow-wrap: anywhere;
    }
    app-more {
      margin-top: 4px;
    }
    .pill {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      margin-right: 4px;
      padding: 0 6px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-s);
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 20px;
      vertical-align: 1px;
      cursor: default;
    }
    .pill.high {
      border-color: color-mix(in oklch, var(--accent-strong) 45%, transparent);
      color: var(--accent-strong);
    }
    .dot {
      width: 6px;
      height: 6px;
      border-radius: 50%;
      background: currentColor;
    }
    q {
      display: block;
      margin: 4px 0;
      padding: 2px 0 2px 10px;
      border-left: 2px solid var(--line-strong);
      color: var(--muted);
      font-size: var(--t-body);
      quotes: none;
      overflow-wrap: anywhere;
    }
    .from {
      display: block;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .said {
      margin-top: 4px;
      color: var(--muted);
      font-size: var(--t-body);
    }
  `,
})
export class CvRecs {
  protected readonly t = inject(I18n).t;
  readonly recs = input.required<readonly RecView[]>();
}
