import { PlaceName } from '../shared/place/place';
import { CompanyLogos } from '../api/company-logos';
import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { EvaluateStage } from '../api/pipeline';
import { VacancyDetail } from '../api/vacancy';
import { problemMessage } from '../api/problem';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHints } from '../shared/key-hints/key-hints';
import { Kv, KvPair } from '../shared/kv/kv';
import { Pager } from '../shared/pager/pager';
import { PickItem, PickList } from '../shared/pick-list/pick-list';
import { Sheet } from '../shared/sheet/sheet';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { shortDay } from '../review/review-view';
import { followEvaluation } from './follow-evaluation';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import { Formats, I18n } from '../i18n/i18n';
import type { Catalog } from '../i18n/en';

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
 * The batch of a waiting vacancy: `Not taken`, `In a batch until 06:42`, or `A batch ran out at 06:42; free
 * again` when its lease has expired or was taken for the other step.
 */
export function batchText(t: Catalog, f: Formats, vacancy: VacancyDetail, now: Date): string {
  const w = t.evaluate.waiting;
  const lease = vacancy.lease;
  if (!lease) return w.notTaken;
  const until = new Date(lease.expiresAt);
  const step = vacancy.status === 'passed' ? 'rating' : 'filter';
  return lease.step === step && until > now ? w.inBatch(f.time(until)) : w.ranOut(f.time(until));
}

/**
 * Vacancies with text the agent has not evaluated yet, as a list: the filter comes first, the rating second. The
 * pane shows the step one waits for, its batch and the beginning of its text.
 */
@Component({
  selector: 'app-waiting-view',
  imports: [
    PlaceName,
    Sheet,
    Toolbar,
    PickList,
    Pager,
    EmptyState,
    CompanyAvatar,
    Kv,
    RouterLink,
    KeyHints,
  ],
  template: `
    <app-sheet variant="split" [stackPane]="true" [paneLabel]="t().evaluate.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ t().evaluate.nav.waiting }}</h2>
            <p>{{ t().evaluate.waiting.lead }}</p>
          </div>
        </div>
        <app-toolbar
          [segments]="segments()"
          [selected]="segment()"
          (selectedChange)="segment.set($event)"
        />
        @if (error(); as message) {
          <p class="notice-error message" role="alert">{{ message }}</p>
        }
        @if (vacancies.hasValue()) {
          @let result = vacancies.value();
          @if (result.items.length > 0) {
            <app-pick-list
              [label]="t().evaluate.waiting.list"
              [items]="rows()"
              [current]="current()"
              (picked)="pick.emit($event)"
            />
            <app-pager
              [(page)]="page"
              [size]="result.size"
              [total]="result.total"
              [label]="t().evaluate.pages"
              [order]="t().evaluate.rated.newestFirst"
            />
          } @else {
            <div class="list-empty">
              <app-empty-state
                [title]="t().evaluate.waiting.emptyTitle"
                [text]="t().evaluate.waiting.emptyText"
              />
            </div>
          }
        } @else if (vacancies.isLoading()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        }
      </div>
      <div pane>
        @if (detail.hasValue() && current()) {
          @let vacancy = detail.value();
          <div class="pane-head">
            <app-company-avatar
              [name]="vacancy.company"
              [size]="48"
              [logo]="logos.logo(vacancy.companyId)"
            />
            <div>
              <h3>{{ vacancy.role }}</h3>
              <p>
                {{ vacancy.company ?? t().shared.hiddenEmployer
                }}<app-place [location]="vacancy" lead=", " />
              </p>
            </div>
          </div>
          <div class="actions">
            <a class="btn" [routerLink]="['/vacancy', vacancy.id]"
              >{{ t().evaluate.open }} <kbd>o</kbd></a
            >
          </div>
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          @if (start(); as text) {
            <section>
              <h4>
                {{ t().evaluate.waiting.textStart
                }}<small>{{ t().evaluate.waiting.firstChars(textLength()) }}</small>
              </h4>
              <p class="text-start">{{ text }}</p>
            </section>
          }
        } @else if (current()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        } @else {
          <p class="pane-empty">{{ t().evaluate.waiting.pick }}</p>
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>
  `,
  styleUrl: './evaluate.css',
  styles: `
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
  protected readonly logos = inject(CompanyLogos);
  private readonly router = inject(Router);

  /** Counts of the pipeline; `null` until read. */
  readonly stage = input<EvaluateStage | null>(null);
  /** The vacancy selected in the query; the first row when absent or not on this page. */
  readonly selected = input<string | null>(null);
  /** The id of the row to select. */
  readonly pick = output<string>();

  protected readonly keys = computed(() => vacancyKeys(this.t().evaluate.keys));
  protected readonly textLength = computed(() => this.i18n.formats().number(TEXT_START));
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

  constructor() {
    followEvaluation(this.vacancies);
  }
  private readonly ids = computed(() => this.items().map((item) => item.id));
  protected readonly current = computed(() => currentOf(this.ids(), this.selected()));
  protected readonly detail = this.api.vacancy(this.current);
  private readonly sources = this.api.sources();

  protected readonly segments = computed<Segment[]>(() => {
    const stage = this.stage();
    const w = this.t().evaluate;
    return [
      {
        id: 'all',
        label: w.waiting.all,
        count: stage ? stage.waitingForFilter + stage.waitingForRating : null,
      },
      { id: 'filter', label: w.steps.filter, count: stage?.waitingForFilter ?? null },
      { id: 'rating', label: w.steps.rating, count: stage?.waitingForRating ?? null },
    ];
  });

  protected readonly rows = computed<PickItem[]>(() =>
    this.items().map((vacancy) => ({
      key: vacancy.id,
      role: vacancy.role,
      company: vacancy.company,
      logo: this.logos.logo(vacancy.companyId),
      location: vacancy,
      pill: this.t().evaluate.steps[vacancy.status === 'passed' ? 'rating' : 'filter'],
      tone: vacancy.status === 'passed' ? 'violet' : 'neutral',
      date: shortDay(this.i18n.formats(), vacancy.postedAt),
    })),
  );

  protected readonly facts = computed<KvPair[]>(() => {
    if (!this.detail.hasValue()) return [];
    const vacancy = this.detail.value();
    const names = new Map(this.sources.value().map((s) => [s.id, s.badge?.name ?? s.id]));
    const rating = vacancy.status === 'passed';
    const t = this.t();
    const w = t.evaluate.waiting;
    const f = this.i18n.formats();
    return [
      { label: w.status, value: rating ? w.passed : w.downloaded },
      { label: w.waitsFor, value: t.evaluate.steps[rating ? 'rating' : 'filter'] },
      { label: w.batch, value: batchText(t, f, vacancy, new Date()) },
      ...(vacancy.postedAt ? [{ label: w.posted, value: shortDay(f, vacancy.postedAt) }] : []),
      {
        label: t.evaluate.source,
        value: vacancy.sources.map((ref) => names.get(ref.source) ?? ref.source).join(', '),
      },
    ];
  });
  protected readonly start = computed(() =>
    this.detail.hasValue() ? textStart(this.detail.value().text) : null,
  );

  protected readonly error = computed(() => {
    const error = this.vacancies.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), true);
    if (!action) return;
    event.preventDefault();
    if (action.kind === 'select') this.pick.emit(action.id);
    else void this.router.navigate(['/vacancy', action.id]);
  }
}
