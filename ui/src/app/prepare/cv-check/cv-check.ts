import { Component, computed, input, inject } from '@angular/core';
import { CvCheck } from '../../api/vacancy';
import type { Catalog } from '../../i18n/en';
import { shortDay } from '../../review/review-view';
import { StatusIcon, StatusKind } from '../../shared/status-icon/status-icon';
import { I18n } from '../../i18n/i18n';

/** What a parser makes of the file, as the first line says it around the file name. */
interface ParseLine {
  readonly kind: StatusKind;
  readonly label: string;
  readonly head: string;
  readonly before: string;
  readonly after: string;
}

type CvWords = Catalog['prepare']['cv'];

function parseLine(w: CvWords, check: CvCheck): ParseLine {
  const more = check.parseIssues.length > 0;
  switch (check.method === 'keywords' ? 'keywords' : check.extractability) {
    case 'keywords':
      return line('idle', w.keywords, more);
    case 'partial':
      return line('warn', w.partial, more);
    case 'none':
      return line('fail', w.unread, more);
    default:
      return line('ok', w.full, more);
  }
}

function line(kind: StatusKind, words: CvWords['full'], more: boolean): ParseLine {
  return {
    kind,
    label: words.label,
    head: words.head,
    before: words.before,
    after: words.after(more),
  };
}

/**
 * The last check of the CV file of a preparation: what a parser reads of it and which words of the vacancy the CV
 * lacks. No score: a number of the words found would lead to fitting the CV to the words. A file that does not read
 * proves nothing by an empty list of gaps, so that line stays neutral there. The icons repeat the bold
 * words next to them, so they are hidden from readers and keep their word in `title` only.
 */
@Component({
  selector: 'app-cv-check',
  imports: [StatusIcon],
  template: `
    <h4>
      {{ t().prepare.cv.title }}
      @if (check(); as c) {
        <small
          >{{ c.method === 'keywords' ? t().prepare.cv.wordsOnly : 'Resume-Matcher' }} ·
          {{ day() }}</small
        >
      }
    </h4>
    @if (check(); as c) {
      @if (parse(); as line) {
        <div class="cv-line">
          <app-status-icon [kind]="line.kind" [label]="line.label" aria-hidden="true" />
          <div class="cv-text">
            <b>{{ line.head }}</b> {{ line.before }} <span class="mono">{{ fileName() }}</span>{{
              line.after
            }}
            @if (c.parseIssues.length > 0) {
              <ul class="cv-issues">
                @for (issue of c.parseIssues; track $index) {
                  <li>{{ issue }}</li>
                }
              </ul>
            }
          </div>
        </div>
      }
      @if (c.gaps.length > 0) {
        <div class="cv-gaps">
          <p>
            <b>{{ t().prepare.cv.notInCv }}</b> {{ t().prepare.cv.notInCvText }}
          </p>
          <ul class="chips" [attr.aria-label]="t().prepare.cv.gapsLabel">
            @for (gap of c.gaps; track $index) {
              <li class="chip">{{ gap }}</li>
            }
          </ul>
        </div>
      } @else if (c.extractability === 'none') {
        <p class="cv-line no-gaps">
          <app-status-icon kind="idle" [label]="t().prepare.cv.noneInText" aria-hidden="true" />
          <span class="cv-text"
            ><b>{{ t().prepare.cv.noneInTextHead }}</b> {{ t().prepare.cv.noneInTextNote }}</span
          >
        </p>
      } @else {
        <p class="cv-line no-gaps">
          <app-status-icon kind="ok" [label]="t().prepare.cv.none" aria-hidden="true" />
          <span class="cv-text"
            ><b>{{ t().prepare.cv.noneHead }}</b> {{ t().prepare.cv.noneNote }}</span
          >
        </p>
      }
    } @else {
      <p class="none">{{ t().prepare.cv.noCheck }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    h4 {
      margin: 0 0 10px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h4 small {
      margin-left: 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
    .cv-line {
      display: flex;
      gap: 10px;
      align-items: flex-start;
      max-width: 68ch;
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .cv-line app-status-icon {
      margin-top: 1px;
    }
    .cv-line b,
    .cv-gaps b {
      color: var(--text);
      font-weight: 500;
    }
    .cv-text {
      min-width: 0;
      overflow-wrap: anywhere;
    }
    .cv-issues {
      margin: 6px 0 0 18px;
      padding: 0;
      list-style: disc;
    }
    .cv-issues li + li {
      margin-top: 2px;
    }
    .cv-gaps {
      margin-top: 14px;
    }
    .no-gaps {
      margin-top: 10px;
    }
    .cv-gaps p {
      margin: 0 0 8px;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .chip {
      display: inline-flex;
      max-width: 100%;
      overflow-wrap: anywhere;
      align-items: center;
      padding: 0 8px;
      border-radius: var(--r-s);
      background: var(--panel-2);
      box-shadow: inset 0 0 0 1px var(--line);
      color: var(--text);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 24px;
    }
    .none {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
  `,
})
export class CvCheckSection {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  /** The check; `null` for a preparation with a CV file but no check recorded, as all before checks were. */
  readonly check = input.required<CvCheck | null>();

  protected readonly parse = computed(() => {
    const check = this.check();
    return check ? parseLine(this.t().prepare.cv, check) : null;
  });
  protected readonly fileName = computed(() => this.check()?.file.split('/').pop() ?? '');
  protected readonly day = computed(() =>
    shortDay(this.i18n.formats(), this.check()?.checkedAt ?? null),
  );
}
