import { Component, computed, input } from '@angular/core';
import { CvCheck } from '../../api/vacancy';
import { shortDay } from '../../review/review-view';
import { StatusIcon, StatusKind } from '../../shared/status-icon/status-icon';

/** What a parser makes of the file, as the first line says it around the file name. */
interface ParseLine {
  readonly kind: StatusKind;
  readonly label: string;
  readonly head: string;
  readonly before: string;
  readonly after: string;
}

function parseLine(check: CvCheck): ParseLine {
  const more = check.parseIssues.length > 0;
  switch (check.method === 'keywords' ? 'keywords' : check.extractability) {
    case 'keywords':
      return {
        kind: 'idle',
        label: 'Not parsed',
        head: 'Not parsed.',
        before:
          'Resume-Matcher is off, so the agent compared the words of the vacancy with the text of',
        after: ' only.',
      };
    case 'partial':
      return {
        kind: 'warn',
        label: 'Read in part',
        head: 'Reads in part.',
        before: 'A parser loses some of',
        after: more ? ':' : '.',
      };
    case 'none':
      return {
        kind: 'fail',
        label: 'Not read',
        head: 'Does not read.',
        before: 'A parser gets no text from',
        after: '; an ATS sees an empty file' + (more ? ':' : '.'),
      };
    default:
      return {
        kind: 'ok',
        label: 'Read in full',
        head: 'Reads in full.',
        before: 'A parser gets all the text of',
        after: more ? '. Worth a look:' : '.',
      };
  }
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
      CV check
      @if (check(); as c) {
        <small>{{ c.method === 'keywords' ? 'words only' : 'Resume-Matcher' }} · {{ day() }}</small>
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
          <p><b>Not in the CV:</b> words of the vacancy the CV as built does not use.</p>
          <ul class="chips" aria-label="Words not in the CV">
            @for (gap of c.gaps; track $index) {
              <li class="chip">{{ gap }}</li>
            }
          </ul>
        </div>
      } @else if (c.extractability === 'none') {
        <p class="cv-line no-gaps">
          <app-status-icon kind="idle" label="No word missing in the text" aria-hidden="true" />
          <span class="cv-text"
            ><b>No word missing in the text.</b> The agent compared the words of the vacancy with
            the text of the CV variant, not with the PDF.</span
          >
        </p>
      } @else {
        <p class="cv-line no-gaps">
          <app-status-icon kind="ok" label="No word missing" aria-hidden="true" />
          <span class="cv-text"
            ><b>No word missing.</b> Every keyword the agent took from the vacancy is in the
            CV.</span
          >
        </p>
      }
    } @else {
      <p class="none">No check of the CV recorded yet.</p>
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
  /** The check; `null` for a preparation with a CV file but no check recorded, as all before checks were. */
  readonly check = input.required<CvCheck | null>();

  protected readonly parse = computed(() => {
    const check = this.check();
    return check ? parseLine(check) : null;
  });
  protected readonly fileName = computed(() => this.check()?.file.split('/').pop() ?? '');
  protected readonly day = computed(() => shortDay(this.check()?.checkedAt ?? null));
}
