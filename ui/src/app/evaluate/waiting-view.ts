import { WriteControl } from '../shared/writes';
import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  Injector,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  TemplateRef,
  untracked,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { CompanyLogos } from '../api/company-logos';
import { JobsApi } from '../api/jobs-api';
import { EvaluateStage } from '../api/pipeline';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { VacancyDetail } from '../api/vacancy';
import type { Catalog } from '../i18n/en';
import { Formats, I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay } from '../review/review-view';
import { focusWhenRendered } from '../shared/focus';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Fact, FactGrid } from '../shared/fact-grid/fact-grid';
import { KeyHints } from '../shared/key-hints/key-hints';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Pager } from '../shared/pager/pager';
import { PlaceName } from '../shared/place/place';
import { Sheet } from '../shared/sheet/sheet';
import { StatusIcon } from '../shared/status-icon/status-icon';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { EvalList, EvalRow } from './eval-list';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { sourceFacts } from './filtered-view';
import { followEvaluation } from './follow-evaluation';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import { phoneWidth } from './phone';
import { shownOnce } from '../shared/shown-once';

const SEGMENTS: Record<string, readonly string[]> = {
  all: ['fetched', 'passed'],
  filter: ['fetched'],
  rating: ['passed'],
};
/** How much of the text the pane shows. */
export const TEXT_START = 600;

/** The first `length` characters of a text, cut at a word with `…`; `null` for no text. */
export function textStart(text: string | null, length = TEXT_START): string | null {
  if (text === null) return null;
  const flat = text.replace(/^- /gm, '').replace(/\s+/g, ' ').trim();
  if (flat.length <= length) return flat;
  const cut = flat.slice(0, length);
  const space = cut.lastIndexOf(' ');
  return (space > length / 2 ? cut.slice(0, space) : cut) + '…';
}

/**
 * The batch a waiting vacancy is in, `In a batch until 06:42`; `null` when no batch holds it now, which is the
 * default and is not printed.
 */
export function batchText(
  t: Catalog,
  f: Formats,
  vacancy: VacancyDetail,
  now: Date,
): string | null {
  const lease = vacancy.lease;
  if (!lease) return null;
  const until = new Date(lease.expiresAt);
  const step = vacancy.status === 'passed' ? 'rating' : 'filter';
  return lease.step === step && until > now ? t.evaluate.waiting.inBatch(f.time(until)) : null;
}

/**
 * Vacancies with text not evaluated yet, as Review's rows with the step each waits for: the filter comes first, the
 * rating second. Those a built-in run gave up on carry the mark Skipped; one notice above the list lets the next
 * built-in run take them again, and the pane says why each was skipped, with a button for that one alone. Without an
 * API key a quiet line names the command that evaluates them.
 */
@Component({
  selector: 'app-waiting-view',
  imports: [
    NgTemplateOutlet,
    Sheet,
    Toolbar,
    EvalList,
    Pager,
    EmptyState,
    LoadProblem,
    CompanyAvatar,
    FactGrid,
    PlaceName,
    StatusIcon,
    RouterLink,
    KeyHints,
    StageProblems,
    WriteControl,
  ],
  template: `
    <app-sheet variant="split" [stackPane]="!phone()" [paneLabel]="t().evaluate.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ t().evaluate.nav.waiting }}</h2>
          </div>
        </div>
        @if (ready()) {
          <app-stage-problems stage="evaluate" [skipped]="false" />
          <app-toolbar
            [segments]="segments()"
            [selected]="segment()"
            (selectedChange)="segment.set($event)"
          />
          @if (skippedCount() > 0 && !busy()) {
            <div class="notice long">
              <app-status-icon kind="info" [label]="w().skippedMark" reach />
              <span
                >{{ w().skippedLine(skippedCount()) }} {{ w().skippedNext(skippedCount()) }}</span
              >
              <button type="button" class="btn" [appWrite]="resetting()" (click)="reset()">
                {{ w().evaluateAgainAll }}
              </button>
            </div>
          }
          <div aria-live="polite">
            @if (resetFailure(); as text) {
              <p class="notice-error message" role="alert" tabindex="-1" data-reset="all">
                {{ text }}
              </p>
            }
            @if (resetDone()) {
              <p class="note message" tabindex="-1" data-reset="all">{{ w().resetDone }}</p>
            }
          </div>
          @if (failed.message(); as message) {
            <app-load-problem class="message" [text]="message" (retried)="failed.retry()" />
          }
          @if (vacancies.hasValue()) {
            @let result = vacancies.value();
            @if (result.items.length > 0) {
              @if (onlyAgentStarts()) {
                <p class="note next-step">
                  {{ w().agentBefore }} <code>/jobs evaluate</code>
                  {{ w().agentAfter(result.total) }}
                </p>
              }
              <app-eval-list
                [label]="w().list"
                [rows]="rows()"
                [current]="current()"
                [expansion]="phone() ? pane : null"
                (picked)="pick.emit($event)"
              />
              <app-pager
                [(page)]="page"
                [size]="result.size"
                [total]="result.total"
                [label]="t().evaluate.pages"
                [order]="t().evaluate.newestFirst"
                onePageQuiet
              />
            } @else {
              <div class="list-empty">
                <app-empty-state [title]="w().emptyTitle" [text]="w().emptyText" />
              </div>
            }
          }
        } @else {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
      <div pane>
        @if (!phone()) {
          <ng-container [ngTemplateOutlet]="pane" />
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>

    <ng-template #pane>
      <div [class.inline]="phone()">
        @if (loaded(); as vacancy) {
          <div class="pane-head">
            <app-company-avatar
              [name]="vacancy.company"
              [size]="48"
              [logo]="logos.logo(vacancy.companyId)"
            />
            <div>
              <h3>{{ vacancy.role }}</h3>
              <p>{{ vacancy.company ?? t().shared.hiddenEmployer }}</p>
            </div>
          </div>
          <div class="actions">
            <a class="btn" [routerLink]="['/vacancy', vacancy.id]"
              >{{ t().evaluate.open }} <kbd aria-hidden="true">o</kbd></a
            >
          </div>
          @if (skippedWhy(); as why) {
            <section>
              <div class="notice">
                <app-status-icon kind="info" [label]="w().skippedMark" reach />
                <span>{{ why }}</span>
                @if (!busy()) {
                  <button
                    type="button"
                    class="btn"
                    [appWrite]="resetting()"
                    (click)="resetOne(vacancy.id)"
                  >
                    {{ w().evaluateAgainOne }}
                  </button>
                }
              </div>
            </section>
          }
          <div aria-live="polite">
            @if (oneFailure(); as text) {
              <p class="notice-error message" role="alert" tabindex="-1" data-reset="one">
                {{ text }}
              </p>
            }
            @if (oneDone()) {
              <p class="note message" tabindex="-1" data-reset="one">{{ w().resetDoneOne }}</p>
            }
          </div>
          <section>
            <app-fact-grid [facts]="facts()" [inline]="phone()" />
          </section>
          @if (start(); as text) {
            <section>
              <h4>{{ t().evaluate.vacancyText }}</h4>
              <p class="text-start">{{ text }}</p>
            </section>
          }
          <ng-template #placeFact>
            <app-place [location]="vacancy" mode="fact" />
          </ng-template>
        } @else if (detailFailed.message(); as message) {
          <app-load-problem [text]="message" (retried)="detailFailed.retry()" />
        } @else if (current()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
    </ng-template>
  `,
  styleUrl: './evaluate.css',
  styles: `
    /* A notice reads as a row of Needs attention on the Digest: an icon, one sentence, the button of the fix. */
    .notice {
      display: grid;
      grid-template-columns: 18px minmax(0, 1fr) auto;
      column-gap: 10px;
      align-items: center;
      margin-top: 12px;
      padding: 6px 0;
      font-size: var(--t-body);
    }
    section > .notice {
      margin-top: 0;
    }
    .notice .btn {
      white-space: nowrap;
    }
    /* Beside the button the sentences of the list would have a few words to a line, and on a phone so would a reason. */
    .long .btn {
      grid-column: 2;
      justify-self: start;
      margin-top: 8px;
    }
    @media (max-width: 899px) {
      section > .notice .btn {
        grid-column: 2;
        justify-self: start;
        margin-top: 8px;
      }
    }
    .next-step {
      margin: 12px 0 0;
    }
    .next-step code {
      white-space: nowrap;
    }
    .text-start {
      margin: 0;
      max-width: 68ch;
      color: var(--muted);
      line-height: 1.6;
    }
  `,
  host: { '(document:keydown)': 'onKey($event)' },
})
export class WaitingView {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().evaluate.waiting);
  protected readonly logos = inject(CompanyLogos);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  protected readonly phone = phoneWidth();

  /** Counts of the pipeline; `null` until read. */
  readonly stage = input<EvaluateStage | null>(null);
  /** The vacancy selected in the query; the first row when absent or not on this page. */
  readonly selected = input<string | null>(null);
  /** The id of the row to select. */
  readonly pick = output<string>();

  protected readonly keys = computed(() => vacancyKeys(this.t().evaluate.keys));
  protected readonly segment = signal('all');
  protected readonly page = linkedSignal({ source: this.segment, computation: () => 0 });
  protected readonly vacancies = this.api.vacancies(() => ({
    status: SEGMENTS[this.segment()],
    source: '',
    q: '',
    page: this.page(),
  }));
  private readonly items = computed(() =>
    this.vacancies.hasValue() ? this.vacancies.value().items : [],
  );
  private readonly ids = computed(() => this.items().map((item) => item.id));
  protected readonly current = computed(() => currentOf(this.ids(), this.selected()));
  protected readonly detail = this.api.vacancy(this.current);
  protected readonly loaded = computed(() =>
    this.detail.hasValue() && this.current() ? this.detail.value() : null,
  );
  private readonly sources = this.api.sources();
  /** The vacancies the built-in evaluation gave up on, by id, with the reason of the last refusal. */
  private readonly skipped = this.api.skippedVacancies();
  /** Empty with Evaluate left to the agent: what the built-in evaluation gave up on matters to it alone. */
  private readonly skippedById = computed(() => {
    const byAgent = this.pipeline.value()?.evaluate.builtIn.blockedBy === 'by_agent';
    const skipped = !byAgent && this.skipped.hasValue() ? this.skipped.value() : [];
    return new Map(skipped.map((s) => [s.vacancyId, s]));
  });
  protected readonly skippedCount = computed(() => this.skippedById().size);
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');

  /** A built-in run goes, so the server would refuse Evaluate again. */
  protected readonly busy = computed(() => {
    const state = this.pipeline.value()?.evaluate.builtIn.state;
    return state !== undefined && state !== 'idle';
  });
  /**
   * Without an API key or a model for a task, or with Evaluate left to the agent, only the agent starts the
   * evaluation; not so while it holds vacancies of the queue.
   */
  protected readonly onlyAgentStarts = computed(() => {
    const stage = this.stage();
    if (!stage || stage.leased > 0) return false;
    const { blockedBy } = stage.builtIn;
    return ['key_missing', 'task_without_model', 'by_agent'].includes(blockedBy ?? '');
  });
  protected readonly resetting = signal(false);
  protected readonly resetDone = signal(false);
  private readonly resetError = signal<unknown>(null);
  protected readonly resetFailure = computed(() => {
    const error = this.resetError();
    if (error === null) return null;
    return error instanceof HttpErrorResponse && error.status === 409
      ? this.w().resetConflict
      : problemMessage(error, this.t().problem);
  });

  /** How Evaluate this one again ended, `error` `null` when the server took it; `null` before it is pressed. */
  private readonly one = signal<{ readonly id: string; readonly error: unknown } | null>(null);
  /** The answer for the selected vacancy; `null` for another one. */
  private readonly oneHere = computed(() => {
    const one = this.one();
    return one?.id === this.current() ? one : null;
  });
  protected readonly oneDone = computed(() => this.oneHere()?.error === null);
  protected readonly oneFailure = computed(() => {
    const error = this.oneHere()?.error;
    return error ? problemMessage(error, this.t().problem) : null;
  });

  /** The list, the skipped marks and, on a phone, the pane under the first row come together. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      !this.skipped.isLoading() &&
      (this.vacancies.error() !== undefined ||
        (this.vacancies.hasValue() &&
          (this.current() === null || this.detail.hasValue() || !!this.detail.error()))),
  );

  constructor() {
    followEvaluation(this.vacancies);
    let seen: number | undefined;
    effect(() => {
      const count = this.pipeline.value()?.evaluate.builtIn.skipped;
      untracked(() => {
        const before = seen;
        seen = count;
        if (before !== undefined && count !== before && this.skipped.hasValue()) {
          this.skipped.reload();
        }
      });
    });
  }

  protected readonly segments = computed<Segment[]>(() => {
    const stage = this.stage();
    const w = this.t().evaluate;
    return [
      {
        id: 'all',
        label: w.waiting.all,
        count: (stage && stage.waitingForFilter + stage.waitingForRating) || null,
      },
      { id: 'filter', label: w.steps.filter, count: stage?.waitingForFilter || null },
      { id: 'rating', label: w.steps.rating, count: stage?.waitingForRating || null },
    ];
  });

  protected readonly rows = computed<EvalRow[]>(() => {
    const t = this.t();
    const f = this.i18n.formats();
    const skipped = this.skippedById();
    return this.items().map((vacancy) => {
      const rating = vacancy.status === 'passed';
      return {
        key: vacancy.id,
        role: vacancy.role,
        company: vacancy.company,
        logo: this.logos.logo(vacancy.companyId),
        location: vacancy,
        date: shortDay(f, vacancy.postedAt),
        pills: [
          {
            text: t.evaluate.steps[rating ? 'rating' : 'filter'],
            tone: rating ? ('violet' as const) : ('neutral' as const),
          },
          ...(skipped.has(vacancy.id)
            ? [{ text: t.evaluate.waiting.skippedMark, tone: 'warn' as const }]
            : []),
        ],
      };
    });
  });

  /** Why the built-in evaluation gave up on the selected vacancy; `null` when it did not. */
  protected readonly skippedWhy = computed(() => {
    const id = this.current();
    const item = id ? this.skippedById().get(id) : undefined;
    return item ? this.w().skippedWhy(item.reason) : null;
  });

  protected readonly facts = computed<Fact[]>(() => {
    const vacancy = this.loaded();
    if (!vacancy) return [];
    const t = this.t();
    const f = this.i18n.formats();
    const names = new Map(readList(this.sources).map((s) => [s.id, s.badge?.name ?? s.id]));
    const batch = batchText(t, f, vacancy, new Date());
    return [
      ...(vacancy.postedAt
        ? [{ label: t.review.facts.posted, value: shortDay(f, vacancy.postedAt) }]
        : []),
      ...(vacancy.city || vacancy.places.length > 0
        ? [
            {
              label: t.review.facts.location,
              value: vacancy.city ?? '',
              template: this.placeFact(),
            },
          ]
        : []),
      ...(batch ? [{ label: this.w().batch, value: batch }] : []),
      ...sourceFacts(t, vacancy, names),
    ];
  });
  protected readonly start = computed(() => textStart(this.loaded()?.text ?? null));

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.vacancies, this.sources, this.skipped],
  );
  /** The selected vacancy has a problem line of its own, in the pane. */
  protected readonly detailFailed = failedReads(
    () => this.t().problem,
    () => [this.detail],
  );

  protected reset(): Promise<void> {
    return this.takeAgain(
      'all',
      () => this.api.resetSkipped(),
      () => this.resetDone.set(true),
      (error) => this.resetError.set(error),
    );
  }

  protected resetOne(id: string): Promise<void> {
    return this.takeAgain(
      'one',
      () => this.api.resetSkippedOne(id),
      () => this.one.set({ id, error: null }),
      (error) => this.one.set({ id, error }),
    );
  }

  /** Sends a reset and reads the marks and counts again, whatever the server says: a refusal means they are old. */
  private async takeAgain(
    line: 'all' | 'one',
    send: () => Promise<void>,
    done: () => void,
    failed: (error: unknown) => void,
  ): Promise<void> {
    if (this.resetting()) return;
    this.resetting.set(true);
    this.resetError.set(null);
    this.resetDone.set(false);
    this.one.set(null);
    try {
      await send();
      done();
    } catch (error) {
      failed(error);
    } finally {
      this.resetting.set(false);
      this.skipped.reload();
      this.pipeline.reload();
      // The button was inactive meanwhile and may be gone: the line that says what happened takes the focus.
      focusWhenRendered(this.injector, () =>
        this.host.querySelector<HTMLElement>(`[data-reset="${line}"]`),
      );
    }
  }

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), true);
    if (!action) return;
    event.preventDefault();
    if (action.kind === 'select') this.pick.emit(action.id);
    else void this.router.navigate(['/vacancy', action.id]);
  }
}
