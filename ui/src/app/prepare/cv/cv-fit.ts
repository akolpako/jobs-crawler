import { HttpErrorResponse, HttpResourceRef } from '@angular/common/http';
import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { CvFinding, CvFit, CvFitCall, CvKeyword } from '../../api/cv';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import { AttentionItem, AttentionList } from '../../digest/attention/attention';
import { I18n } from '../../i18n/i18n';
import { FollowUpClicks } from '../../shared/follow-up-clicks';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { injectNextChange } from '../../shared/next-change';
import { Tip } from '../../shared/tip/tip';
import { Writes } from '../../shared/writes';
import { AdviceCall, CvAdvicePart } from './cv-advice';
import { CvChecks } from './cv-checks';
import { ADVICE_POLL_MS } from './cv-panel';
import { fitLines } from './cv-fit-view';
import { CvRecs, RecView } from './cv-recs';
import { firstSentence } from './cv-text';

/** A call not asked yet: what a vacancy shows before its first recommendations. */
const NOT_ASKED: AdviceCall = {
  state: 'none',
  reason: null,
  at: null,
  by: null,
  model: null,
  provider: null,
  costUsd: null,
};

/** The target of the start of the recommendations for one vacancy. */
function target(vacancyId: string): string {
  return `cv-fit:${vacancyId}`;
}

/** Required words first, then preferred, then the words without importance. */
const ORDER: Readonly<Record<string, number>> = { required: 0, preferred: 1 };

function byImportance(a: CvKeyword, b: CvKeyword): number {
  return (ORDER[a.importance ?? ''] ?? 2) - (ORDER[b.importance ?? ''] ?? 2);
}

/** A word of the vacancy as a chip: a dot for a required one, its importance in its bubble. */
interface WordChip {
  readonly term: string;
  readonly required: boolean;
  /** `null` for a word with nothing to say: no bubble and no Tab stop. */
  readonly tip: string | null;
}

/** Your CV is the place where a missing or unreadable CV is fixed. */
const CV_LINK = '/prepare';
const CV_QUERY = { list: 'cv' };

/**
 * The CV for one vacancy: the words of the vacancy in your CV and not in it (no score and no share), the language of
 * the vacancy against the CV and whether the top of the CV names the role, the passed ones collapsed. Then the
 * recommendations of the model for this vacancy, only by the button. It reads `GET /api/vacancies/{id}/cv-fit` itself
 * and again every 2 seconds while a call runs. The page shows the tab only with a CV that has text; should it be
 * deleted meanwhile, one problem row leads to Your CV.
 */
@Component({
  selector: 'app-cv-fit',
  imports: [AttentionList, CvAdvicePart, CvChecks, CvRecs, LoadProblem, Tip],
  template: `
    @let w = t().prepare.fit;
    @if (loadError(); as message) {
      <section>
        <app-load-problem [text]="message" (retried)="read().reload()" />
      </section>
    } @else if (fit(); as found) {
      @if (missingCv(); as item) {
        <section><app-attention [items]="[item]" /></section>
      } @else {
        <section>
          @if (inCv().length + missing().length > 0) {
            <dl class="fit-words">
              @if (inCv().length > 0) {
                <div>
                  <dt [appTip]="picked()" tipReach>{{ w.inCv }}</dt>
                  <dd>
                    <ul class="chips">
                      @for (word of inCv(); track word.term) {
                        <li class="chip found" [appTip]="word.tip" [tipReach]="word.tip !== null">
                          @if (word.required) {
                            <span class="dot" aria-hidden="true"></span>
                          }
                          {{ word.term }}
                        </li>
                      }
                    </ul>
                  </dd>
                </div>
              }
              @if (missing().length > 0) {
                <div>
                  <dt [appTip]="picked()" tipReach>{{ w.notInCv }}</dt>
                  <dd>
                    <ul class="chips">
                      @for (word of missing(); track word.term) {
                        <li class="chip gap" [appTip]="word.tip" tipReach>
                          @if (word.required) {
                            <span class="dot" aria-hidden="true"></span>
                          }
                          {{ word.term }}
                        </li>
                      }
                    </ul>
                  </dd>
                </div>
              }
            </dl>
          } @else {
            <p class="lead">{{ w.noWords }}</p>
          }
          <app-cv-checks [lines]="lines()" />
        </section>
        <section>
          <h4>{{ t().cv.recommendations }}</h4>
          <app-cv-advice
            target="vacancy"
            [call]="found.fit ?? notAsked"
            [advice]="found.advice"
            [busy]="busy()"
            [sending]="sending()"
            [error]="startError()"
            (start)="startFit()"
          >
            <app-cv-recs [recs]="recs()" />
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
      max-width: 720px;
      margin-top: 24px;
    }
    h4 {
      margin: 0 0 8px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .lead {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    app-cv-checks {
      margin-top: 16px;
    }
    app-cv-checks:empty {
      display: none;
    }
    .fit-words {
      display: grid;
      gap: 8px;
      margin: 0;
    }
    .fit-words > div {
      display: grid;
      grid-template-columns: 112px minmax(0, 1fr);
      column-gap: 12px;
      align-items: baseline;
    }
    dt {
      justify-self: start;
      border-radius: var(--r-s);
      color: var(--muted);
      font-size: var(--t-body);
      cursor: default;
    }
    dd {
      margin: 0;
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
      align-items: center;
      gap: 5px;
      max-width: 100%;
      padding: 0 8px;
      border-radius: var(--r-s);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 24px;
      overflow-wrap: anywhere;
      cursor: default;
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
    .dot {
      flex: none;
      width: 6px;
      height: 6px;
      border-radius: 50%;
      background: currentColor;
    }
    @media (max-width: 599px) {
      .fit-words > div {
        grid-template-columns: minmax(0, 1fr);
        row-gap: 4px;
      }
    }
    @media (max-width: 899px) {
      .chips {
        gap: 16px 6px;
        padding-block: 8px;
      }
    }
  `,
})
export class CvFitPart {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly writes = inject(Writes);
  private readonly followUps = new FollowUpClicks();
  private readonly nextChange = injectNextChange();

  readonly vacancyId = input.required<string>();
  /** The start was refused for the status of the vacancy; carries the text of the refusal. */
  readonly refused = output<string>();

  protected readonly notAsked = NOT_ASKED;
  /** The read of the fit when the page reads it, so the page can wait for it; none for a read of its own. */
  readonly fitRead = input<HttpResourceRef<CvFit | undefined>>();
  private readonly ownRead = this.api.cvFit(() => (this.fitRead() ? null : this.vacancyId()));
  protected readonly read = computed(() => this.fitRead() ?? this.ownRead);
  /** The start of the recommendations met a call of another tab. */
  protected readonly busy = signal(false);
  protected readonly startError = signal<string | null>(null);
  protected readonly sending = computed(() => this.writes.has(target(this.vacancyId())));

  protected readonly fit = computed(() => (this.read().hasValue() ? this.read().value() : null));
  protected readonly loadError = computed(() => {
    const error = this.read().error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  /** No CV, or one without text: one row with the way to Your CV. */
  protected readonly missingCv = computed((): AttentionItem | null => {
    const fit = this.fit();
    const t = this.t();
    if (!fit) return null;
    if (!fit.cv) {
      return {
        status: 'idle',
        label: t.prepare.noCvLabel,
        text: t.prepare.noCv,
        fix: t.cv.add,
        link: CV_LINK,
        queryParams: CV_QUERY,
      };
    }
    if (fit.text) return null;
    return {
      status: 'fail',
      label: t.cv.findings.notRead,
      text: t.prepare.noText,
      fix: t.prepare.uploadText,
      link: CV_LINK,
      queryParams: CV_QUERY,
    };
  });

  private readonly keywords = computed((): CvFinding | null => {
    return this.fit()?.findings.find((finding) => finding.key === 'keywords') ?? null;
  });
  /** How the words were picked, in the bubble of the label of each row. */
  protected readonly picked = computed(() => {
    const w = this.t().prepare.fit;
    return this.keywords()?.source === 'model' ? w.pickedByModel : w.pickedByShape;
  });
  private readonly words = computed(() =>
    [...(this.keywords()?.keywords ?? [])].sort(byImportance),
  );
  protected readonly inCv = computed(() =>
    this.words()
      .filter((word) => word.found)
      .map((word) => this.chip(word, null)),
  );
  protected readonly missing = computed(() =>
    this.words()
      .filter((word) => !word.found)
      .map((word) => this.chip(word, this.t().prepare.fit.gapTip)),
  );
  protected readonly lines = computed(() =>
    fitLines(this.t(), this.i18n.formats(), this.fit()?.findings ?? []),
  );
  protected readonly recs = computed((): RecView[] => {
    const t = this.t();
    const w = t.prepare.fit;
    return (this.fit()?.fit?.recommendations ?? []).map((rec) => {
      const [sentence, rest] = firstSentence(rec.suggestion);
      return {
        about: w.kinds[rec.kind] ?? rec.kind,
        high: rec.priority === 'high',
        priority: t.cv.advice.priority(t.cv.advice.priorities[rec.priority] ?? rec.priority),
        sentence,
        quotes: [
          { from: w.fromVacancy, text: rec.vacancyQuote },
          { from: t.cv.advice.fromCv, text: rec.cvQuote },
        ].filter((quote) => quote.text.trim() !== ''),
        rest: rest ? [rest] : [],
      };
    });
  });

  constructor() {
    effect((onCleanup) => {
      const call: CvFitCall | null = this.fit()?.fit ?? null;
      if (call?.state !== 'running') return;
      const timer = setTimeout(() => this.read().reload(), ADVICE_POLL_MS);
      onCleanup(() => clearTimeout(timer));
    });
    effect(() => {
      this.vacancyId();
      this.busy.set(false);
      this.startError.set(null);
    });
  }

  /** Starts the call unless one is being started; busy until the fit is read again. */
  protected startFit(): Promise<void> {
    const id = this.vacancyId();
    return this.writes.run(target(id), async () => {
      this.followUps.started();
      this.busy.set(false);
      this.startError.set(null);
      let failure: unknown = null;
      try {
        await this.api.startCvFit(id);
      } catch (error) {
        failure = error;
      }
      // Another vacancy was opened meanwhile: the answer is not about what is shown.
      if (this.vacancyId() !== id) return;
      if (failure !== null) this.startRefused(failure);
      const shown = this.nextChange(() => this.answer());
      this.read().reload();
      await shown;
    });
  }

  private startRefused(error: unknown): void {
    const message = problemMessage(error, this.t().problem);
    if (isAlreadyRunning(error)) this.busy.set(true);
    else this.startError.set(message);
    if (isStatusRefusal(error)) this.refused.emit(message);
  }

  /** What the last read gave, the fit or its error. */
  private answer(): unknown {
    const read = this.read();
    return read.hasValue() ? read.value() : read.error();
  }

  private chip(word: CvKeyword, also: string | null): WordChip {
    const w = this.t().prepare.fit;
    const importance = word.importance ? (w.importanceTip[word.importance] ?? null) : null;
    const tip = [importance, also].filter((part) => part !== null).join('. ');
    return { term: word.term, required: word.importance === 'required', tip: tip || null };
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
