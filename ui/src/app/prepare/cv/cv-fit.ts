import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CvFinding, CvFitCall, CvKeyword } from '../../api/cv';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { Pill } from '../../shared/pill/pill';
import { AdviceCall, CvAdvicePart } from './cv-advice';
import { CvLine } from './cv-line';
import { ADVICE_POLL_MS } from './cv-panel';
import { fitLines } from './cv-fit-view';

/** A call not asked yet: what a vacancy shows before its first recommendations. */
const NOT_ASKED: AdviceCall = {
  state: 'none',
  reason: null,
  at: null,
  by: null,
  model: null,
  costUsd: null,
};

/** Required words first, then preferred, then the words without importance. */
const ORDER: Readonly<Record<string, number>> = { required: 0, preferred: 1 };

function byImportance(a: CvKeyword, b: CvKeyword): number {
  return (ORDER[a.importance ?? ''] ?? 2) - (ORDER[b.importance ?? ''] ?? 2);
}

interface FitWords {
  readonly importanceHead: Readonly<Record<string, string>>;
  readonly importance: Readonly<Record<string, string>>;
  readonly group: (list: string, importance: string) => string;
}

/** Words of one importance, with the head shown above them; words without importance have none. */
interface WordGroup {
  readonly key: string;
  readonly head: string | null;
  /** The name of the list for a screen reader: `In your CV, required`. */
  readonly label: string;
  readonly words: readonly CvKeyword[];
}

/**
 * Sorted words split by importance, keeping their order. When no word has an importance there is one group without a
 * head, named as the whole list.
 */
function importanceGroups(words: readonly CvKeyword[], list: string, w: FitWords): WordGroup[] {
  const groups: (WordGroup & { readonly words: CvKeyword[] })[] = [];
  for (const word of words) {
    const key = word.importance ?? '';
    const last = groups.at(-1);
    if (last?.key === key) {
      last.words.push(word);
      continue;
    }
    groups.push({
      key,
      head: key ? (w.importanceHead[key] ?? key) : null,
      label: key ? w.group(list, w.importance[key] ?? key) : list,
      words: [word],
    });
  }
  return groups;
}

/**
 * The CV for one vacancy, without a model: the words of the vacancy found in the CV and those not found (no score and
 * no share), the language of the vacancy against the CV and whether the top of the CV names the role. Then the
 * recommendations of the model for this vacancy, only by the button. Without a CV it leads to Your CV; with a CV whose
 * text was not read it says so. It reads `GET /api/vacancies/{id}/cv-fit` itself and again every 2 seconds while a
 * call runs.
 */
@Component({
  selector: 'app-cv-fit',
  imports: [CvAdvicePart, CvLine, Pill, RouterLink],
  template: `
    @let w = t().prepare.fit;
    @if (loadError(); as message) {
      <section>
        <h4>{{ w.title }}</h4>
        <app-cv-line kind="fail" [label]="w.failedLabel"
          ><b>{{ w.failed }}</b> {{ message }}</app-cv-line
        >
        <button type="button" class="btn retry" (click)="read.reload()">
          {{ t().cv.advice.retry }}
        </button>
      </section>
    } @else if (fit(); as found) {
      @if (!found.cv) {
        <section>
          <h4>{{ w.title }}</h4>
          <p class="lead">{{ w.noCv }}</p>
          <a class="btn primary" routerLink="/prepare" [queryParams]="{ list: 'cv' }">{{
            t().cv.add
          }}</a>
        </section>
      } @else if (!found.text) {
        <section>
          <h4>{{ w.title }}</h4>
          <app-cv-line kind="fail" [label]="t().cv.findings.notRead"
            ><b>{{ w.noText }}</b> {{ w.noTextRest }}
            <a routerLink="/prepare" [queryParams]="{ list: 'cv' }">{{ t().cv.view }}</a>
            {{ w.noTextEnd }}</app-cv-line
          >
        </section>
      } @else {
        <section>
          <h4>
            {{ w.title }}<small>{{ byModel() ? w.byModel : w.byShape }}</small>
          </h4>
          @if (inCv().length > 0) {
            <p class="words-head">
              <b>{{ w.inCv }}</b>
            </p>
            @for (group of inCvGroups(); track group.key) {
              @if (group.head) {
                <p class="group-head" aria-hidden="true">{{ group.head }}</p>
              }
              <ul class="chips" [attr.aria-label]="group.label">
                @for (word of group.words; track word.term) {
                  <li class="chip found">{{ word.term }}</li>
                }
              </ul>
            }
          }
          @if (missing().length > 0) {
            <p class="words-head">
              <b>{{ w.notInCv }}</b> {{ w.notInCvRest }}
            </p>
            @for (group of missingGroups(); track group.key) {
              @if (group.head) {
                <p class="group-head" aria-hidden="true">{{ group.head }}</p>
              }
              <ul class="chips" [attr.aria-label]="group.label">
                @for (word of group.words; track word.term) {
                  <li class="chip gap">{{ word.term }}</li>
                }
              </ul>
            }
          }
          @if (inCv().length === 0 && missing().length === 0) {
            <p class="lead">{{ w.noWords }}</p>
          }
          <ul class="lines">
            @for (line of lines(); track $index) {
              <li>
                <app-cv-line [kind]="line.kind" [label]="line.label"
                  ><b>{{ line.head }}</b> {{ line.rest }}</app-cv-line
                >
              </li>
            }
          </ul>
        </section>
        <section>
          <h4>{{ w.recommendations }}</h4>
          <app-cv-advice
            [call]="found.fit ?? notAsked"
            [advice]="found.advice"
            [busy]="busy()"
            [error]="startError()"
            [noneText]="w.none"
            (start)="startFit()"
          >
            <ol class="recs">
              @for (rec of found.fit?.recommendations ?? []; track $index) {
                <li>
                  <div class="meta">
                    <app-pill
                      [tone]="rec.priority === 'high' ? 'violet' : 'neutral'"
                      [text]="t().cv.advice.priorities[rec.priority] ?? rec.priority"
                    />
                    <app-pill [text]="w.kinds[rec.kind] ?? rec.kind" />
                  </div>
                  @if (rec.vacancyQuote) {
                    <q
                      ><span class="from">{{ w.fromVacancy }}</span
                      >{{ rec.vacancyQuote }}</q
                    >
                  }
                  @if (rec.cvQuote) {
                    <q
                      ><span class="from">{{ t().cv.advice.fromCv }}</span
                      >{{ rec.cvQuote }}</q
                    >
                  }
                  <p class="suggestion">{{ rec.suggestion }}</p>
                </li>
              }
            </ol>
          </app-cv-advice>
        </section>
      }
    }
  `,
  styles: `
    :host {
      display: block;
    }
    section {
      margin-top: 26px;
      max-width: 720px;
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
    .lead,
    .words-head {
      margin: 0 0 6px;
      max-width: 68ch;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .lead {
      margin-bottom: 12px;
    }
    .words-head b {
      color: var(--text);
      font-weight: 500;
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      margin: 6px 0 12px;
      padding: 0;
      list-style: none;
    }
    .chip {
      max-width: 100%;
      padding: 0 8px;
      border-radius: var(--r-s);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 24px;
      overflow-wrap: anywhere;
    }
    .chip.found {
      background: var(--plus-soft);
      color: var(--plus);
    }
    .chip.gap {
      background: var(--panel-2);
      color: var(--text);
      box-shadow: inset 0 0 0 1px var(--line);
    }
    .group-head {
      margin: 8px 0 0;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .lines {
      display: grid;
      gap: 8px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .retry {
      margin-top: 10px;
    }
    .recs {
      margin: 0;
      padding: 0;
      list-style: none;
      max-width: 76ch;
    }
    .recs > li {
      padding: 12px 0;
      border-top: 1px solid var(--line);
    }
    .recs > li:first-child {
      border-top: 0;
      padding-top: 4px;
    }
    .meta {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      align-items: center;
      margin-bottom: 6px;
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
    q .from {
      display: block;
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .suggestion {
      margin: 4px 0 0;
    }
  `,
})
export class CvFitPart {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  readonly vacancyId = input.required<string>();
  /** The start was refused for the status of the vacancy; carries the text of the refusal. */
  readonly refused = output<string>();

  protected readonly notAsked = NOT_ASKED;
  protected readonly read = this.api.cvFit(() => this.vacancyId());
  /** The start of the recommendations met a call of another tab. */
  protected readonly busy = signal(false);
  protected readonly startError = signal<string | null>(null);

  protected readonly fit = computed(() => (this.read.hasValue() ? this.read.value() : null));
  protected readonly loadError = computed(() => {
    const error = this.read.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  private readonly keywords = computed((): CvFinding | null => {
    return this.fit()?.findings.find((finding) => finding.key === 'keywords') ?? null;
  });
  protected readonly byModel = computed(() => this.keywords()?.source === 'model');
  private readonly words = computed(() =>
    [...(this.keywords()?.keywords ?? [])].sort(byImportance),
  );
  protected readonly inCv = computed(() => this.words().filter((word) => word.found));
  protected readonly missing = computed(() => this.words().filter((word) => !word.found));
  protected readonly inCvGroups = computed(() =>
    importanceGroups(this.inCv(), this.t().prepare.fit.inCv, this.t().prepare.fit),
  );
  protected readonly missingGroups = computed(() =>
    importanceGroups(this.missing(), this.t().prepare.fit.notInCvLabel, this.t().prepare.fit),
  );
  protected readonly lines = computed(() =>
    fitLines(this.t(), this.i18n.formats(), this.fit()?.findings ?? []),
  );

  constructor() {
    effect((onCleanup) => {
      const call: CvFitCall | null = this.fit()?.fit ?? null;
      if (call?.state !== 'running') return;
      const timer = setTimeout(() => this.read.reload(), ADVICE_POLL_MS);
      onCleanup(() => clearTimeout(timer));
    });
    effect(() => {
      this.vacancyId();
      this.busy.set(false);
      this.startError.set(null);
    });
  }

  protected async startFit(): Promise<void> {
    this.busy.set(false);
    this.startError.set(null);
    try {
      await this.api.startCvFit(this.vacancyId());
    } catch (error) {
      const message = problemMessage(error, this.t().problem);
      if (isAlreadyRunning(error)) this.busy.set(true);
      else this.startError.set(message);
      if (isStatusRefusal(error)) this.refused.emit(message);
    }
    this.read.reload();
  }
}

/** Only the conflict of a call already going lists its runs; a status the vacancy left Prepare for is a refusal. */
function isAlreadyRunning(error: unknown): boolean {
  return (
    error instanceof HttpErrorResponse &&
    error.status === 409 &&
    Array.isArray((error.error as { runIds?: unknown } | null)?.runIds)
  );
}

/** A conflict without runs: the vacancy is in a status that has no recommendations. */
function isStatusRefusal(error: unknown): boolean {
  return error instanceof HttpErrorResponse && error.status === 409 && !isAlreadyRunning(error);
}
