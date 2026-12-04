import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';

/** A red flag of the company under a vacancy: the fact, where it comes from and when. */
@Component({
  selector: 'app-red-flag',
  template: `
    <div class="redflag" role="note">
      <span class="ico" aria-hidden="true">
        <svg class="i" viewBox="0 0 24 24"><path d="M5 21V4M5 4h11l-2 4 2 4H5" /></svg>
      </span>
      <span>
        <b>{{ t().shared.redFlag }}</b> {{ fact() }}
        <span class="src">
          @if (source(); as url) {
            <a [href]="url" target="_blank" rel="noopener noreferrer">{{ host() }}</a>
          }
          <span>{{ when() }}</span></span
        >
      </span>
    </div>
  `,
  styles: `
    .redflag {
      display: grid;
      grid-template-columns: 30px 1fr;
      column-gap: 10px;
      align-items: center;
      margin-top: 12px;
      padding: 10px 12px;
      border: 1px solid var(--red-line);
      border-radius: var(--r-m);
      background: var(--red-soft);
      font-size: var(--t-body);
    }
    .ico {
      display: grid;
      place-items: center;
      width: 30px;
      height: 30px;
      border-radius: var(--r-s);
      background: var(--panel);
      color: var(--red);
    }
    .ico svg {
      width: 15px;
      height: 15px;
    }
    b {
      color: var(--red);
      font-weight: 500;
    }
    .src {
      display: block;
      color: var(--muted);
    }
    .src a {
      color: inherit;
    }
  `,
})
export class RedFlag {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  readonly fact = input.required<string>();
  /** `null` when the fact has no link. */
  readonly source = input<string | null>(null);
  /** ISO date of the fact, or year and month such as `2026-03`. */
  readonly date = input.required<string>();

  /** The site the fact comes from, such as `news.example`; the whole text when it is no URL. */
  protected readonly host = computed(() => {
    const source = this.source() ?? '';
    try {
      return new URL(source).hostname.replace(/^www\./, '');
    } catch {
      return source;
    }
  });

  /** `12 Mar 2026`, or `Mar 2026` for a month; after the source with a comma. */
  protected readonly when = computed(() => {
    const date = this.date();
    const day = new Date(date + (date.length === 7 ? '-15' : '') + 'T12:00');
    const formats = this.i18n.formats();
    const text = date.length === 7 ? formats.month(day) : formats.date(day);
    return (this.source() ? ', ' : '') + text;
  });
}
