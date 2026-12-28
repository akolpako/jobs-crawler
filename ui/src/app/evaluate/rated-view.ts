import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { CompanyLogos } from '../api/company-logos';
import { CriteriaVersion } from '../api/criteria';
import { JobsApi } from '../api/jobs-api';
import { Pipeline } from '../api/pipeline';
import { WATCH_LIST } from '../api/review';
import { failedReads, readList } from '../api/failed-reads';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay, vacancyFacts } from '../review/review-view';
import { reviewsText } from '../review/vacancy-preview/vacancy-preview';
import { Chip } from '../shared/chip/chip';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { CompanyCard } from '../shared/company-card/company-card';
import { EmptyState } from '../shared/empty-state/empty-state';
import { FactGrid } from '../shared/fact-grid/fact-grid';
import { KeyHints } from '../shared/key-hints/key-hints';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Pager } from '../shared/pager/pager';
import { PlaceName } from '../shared/place/place';
import { RedFlag } from '../shared/red-flag/red-flag';
import { Score } from '../shared/score/score';
import { Sheet } from '../shared/sheet/sheet';
import { byBuiltIn, statusPill } from '../shared/status-words';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { MinusMark, minusMarks, VacancyText } from '../shared/vacancy-text/vacancy-text';
import { ratingBreakdown, ratingChips, recentRedFlags } from '../vacancy/vacancy-view';
import { EvalList, EvalRow } from './eval-list';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { followEvaluation } from './follow-evaluation';
import { groupName } from './group-name';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import { phoneWidth } from './phone';
import { shownOnce } from '../shared/shown-once';

/** Statuses a rated vacancy can have: new, then decided by the user or taken down. */
export const RATED_STATUSES = [
  'new',
  'shortlisted',
  'rejected',
  'preparing',
  'prepared',
  'applied',
  'closed',
];
/** The group of every rated vacancy: without it a closed one that was never rated is listed too. */
const RATED_GROUP = 'rated';
const SEGMENTS: Record<string, readonly string[]> = {
  all: RATED_STATUSES,
  new: ['new'],
  decided: RATED_STATUSES.filter((status) => status !== 'new'),
};

/** `Score 80 to 100` for a band of the version; `null` for the watch list or a band the version lacks. */
export function bandRule(
  range: (from: number, to: number) => string,
  version: CriteriaVersion | null,
  band: string,
): string | null {
  const found = version?.bands.find((item) => item.key === band);
  return found ? range(found.from, found.to) : null;
}

/**
 * How many vacancies each segment holds, of a band, the watch list or, for `null`, all; still new is what Review
 * counts, and the rest of the rated ones are decided.
 */
export function ratedCounts(
  pipeline: Pipeline,
  group: string | null,
): Record<'all' | 'new' | 'decided', number> {
  const { evaluate, review } = pipeline;
  const all = group === null ? evaluate.rated : (evaluate.ratedByGroup[group] ?? 0);
  const still =
    group === null
      ? Object.values(review.byGroup).reduce((sum, n) => sum + n, review.watched)
      : group === WATCH_LIST
        ? review.watched
        : (review.byGroup[group] ?? 0);
  return { all, new: still, decided: all - still };
}

/**
 * Vacancies that passed the filters, all or of one band, in Review's rows with the score tile; "New" is what a rated
 * vacancy is until the user decides, so only a decision stands on a row. The pane is Review's: the actions, why it is
 * in its band with the score in the heading, the chips and the company's red flags, the facts, the company and the
 * text with the quotes of the minuses marked.
 */
@Component({
  selector: 'app-rated-view',
  imports: [
    NgTemplateOutlet,
    Sheet,
    Toolbar,
    EvalList,
    Pager,
    EmptyState,
    LoadProblem,
    CompanyAvatar,
    CompanyCard,
    Chip,
    Score,
    RedFlag,
    FactGrid,
    PlaceName,
    VacancyText,
    RouterLink,
    KeyHints,
    StageProblems,
  ],
  template: `
    <app-sheet variant="split" [stackPane]="!phone()" [paneLabel]="t().evaluate.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ group() ? groupName() : t().evaluate.nav.rated }}</h2>
          </div>
        </div>
        @if (ready()) {
          <app-stage-problems stage="evaluate" />
          <app-toolbar
            [segments]="segments()"
            [selected]="segment()"
            (selectedChange)="segment.set($event)"
            [(search)]="search"
            [searchLabel]="t().evaluate.rated.search"
          />
          @if (failed.message(); as message) {
            <app-load-problem class="message" [text]="message" (retried)="failed.retry()" />
          }
          @if (vacancies.hasValue()) {
            @let result = vacancies.value();
            @if (result.items.length > 0) {
              <app-eval-list
                [label]="t().evaluate.rated.list"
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
                [order]="group() ? t().evaluate.rated.highestFirst : t().evaluate.newestFirst"
                onePageQuiet
              />
            } @else {
              <div class="list-empty">
                <app-empty-state
                  [title]="t().evaluate.rated.emptyTitle"
                  [text]="t().evaluate.rated.emptyText"
                />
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
          @if (vacancy.rating; as rating) {
            <section class="why">
              <h4>
                {{ t().review.why(bandName(t(), rating.group), rating.group) }}
                @if (rating.score !== null) {
                  <app-score
                    [score]="rating.score"
                    [band]="rating.group"
                    [breakdown]="scoreTip()"
                    reach
                  />
                }
              </h4>
              @if (chips().length > 0) {
                <div class="chips">
                  @for (chip of chips(); track $index) {
                    <app-chip
                      touch
                      [kind]="chip.kind"
                      [text]="chip.text"
                      [hint]="chip.hint"
                      [action]="
                        chip.n !== undefined && quoted().has(chip.n)
                          ? t().shared.chip.showInText
                          : null
                      "
                      (pressed)="text()?.reveal(chip.n!)"
                    />
                  }
                </div>
              }
              @for (flag of redFlags(); track $index) {
                <app-red-flag [fact]="flag.fact" [source]="flag.source" [date]="flag.date" />
              }
            </section>
          }
          <section>
            <app-fact-grid [facts]="facts()" [inline]="phone()" />
          </section>
          @if (brief(); as text) {
            <section>
              <h4>{{ t().review.company }}</h4>
              <app-company-card
                [brief]="text"
                [sources]="briefSources()"
                [suggestions]="briefSuggestions()"
                [reviews]="reviews()"
                [interviewStyle]="interview()"
                short
              />
            </section>
          } @else if (companyFailed.message(); as message) {
            <section>
              <h4>{{ t().review.company }}</h4>
              <app-load-problem [text]="message" (retried)="companyFailed.retry()" />
            </section>
          }
          <section>
            <h4>{{ t().evaluate.vacancyText }}</h4>
            <app-vacancy-text
              [text]="vacancy.text"
              [minuses]="minuses()"
              [translation]="vacancy.translation"
            />
          </section>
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
    .why h4 {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    app-red-flag {
      display: block;
      margin-top: 12px;
    }
  `,
  host: { '(document:keydown)': 'onKey($event)' },
})
export class RatedView {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly logos = inject(CompanyLogos);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  protected readonly phone = phoneWidth();

  /** A band key, or `watch`; `null` for every one. */
  readonly group = input<string | null>(null);
  /** The name of the band, such as `Green`. */
  readonly groupName = input('');
  /** The vacancy selected in the query; the first row when absent or not on this page. */
  readonly selected = input<string | null>(null);
  /** The id of the row to select. */
  readonly pick = output<string>();

  protected readonly keys = computed(() => vacancyKeys(this.t().evaluate.keys));
  protected readonly bandName = groupName;
  protected readonly segment = signal('all');
  protected readonly search = signal('');
  private readonly q = signal('');
  protected readonly page = linkedSignal({
    source: () => [this.group(), this.segment(), this.q()],
    computation: () => 0,
  });

  protected readonly vacancies = this.api.vacancies(() => ({
    status: SEGMENTS[this.segment()],
    group: this.group() ?? RATED_GROUP,
    source: '',
    q: this.q(),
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
  protected readonly company = this.api.company(() => this.loaded()?.companyId ?? null);
  private readonly versions = this.api.criteriaVersions();
  private readonly sources = this.api.sources();
  protected readonly text = viewChild(VacancyText);
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');

  /**
   * The list and, on a phone, the pane under its first row with its company come together, so nothing moves when they
   * answer.
   */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      (this.vacancies.error() !== undefined ||
        (this.vacancies.hasValue() && (this.current() === null || this.paneAnswered()))),
  );

  private paneAnswered(): boolean {
    if (this.detail.error()) return true;
    if (!this.detail.hasValue()) return false;
    return !this.detail.value().companyId || !this.company.isLoading();
  }

  /** The counts of the whole group, whatever the search; a zero is not printed. */
  protected readonly segments = computed<readonly Segment[]>(() => {
    const w = this.t().evaluate.rated.segments;
    const pipeline = this.pipeline.value();
    const counts = pipeline ? ratedCounts(pipeline, this.group()) : null;
    return (['all', 'new', 'decided'] as const).map((id) => ({
      id,
      label: w[id],
      count: counts?.[id] || null,
    }));
  });

  /** The version the selected vacancy was rated by. */
  private readonly version = computed<CriteriaVersion | null>(() => {
    const number = this.loaded()?.criteriaVersion;
    const versions = readList(this.versions);
    return versions.find((version) => version.version === number) ?? null;
  });

  protected readonly rows = computed<EvalRow[]>(() => {
    const t = this.i18n.t();
    const f = this.i18n.formats();
    return this.items().map((vacancy) => {
      const pill = statusPill(t.shared, vacancy.status);
      return {
        key: vacancy.id,
        role: vacancy.role,
        company: vacancy.company,
        logo: this.logos.logo(vacancy.companyId),
        location: vacancy,
        date: shortDay(f, vacancy.postedAt),
        pills: vacancy.status === 'new' ? [] : [pill],
        ...(vacancy.score !== null && vacancy.group
          ? { score: { value: vacancy.score, band: vacancy.group, breakdown: vacancy.breakdown } }
          : {}),
      };
    });
  });

  protected readonly chips = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingChips(this.i18n.t().shared, vacancy, this.version()) : [];
  });
  /** What the score is summed from, when it was given and by whom. */
  protected readonly scoreTip = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy) return null;
    const w = this.t().evaluate.rated;
    const breakdown = ratingBreakdown(this.i18n.t().shared, vacancy, this.version());
    const by = byBuiltIn(vacancy, 'new') ? w.byBuiltIn : w.byAgent;
    const when = vacancy.evaluatedAt
      ? w.ratedOn(shortDay(this.i18n.formats(), vacancy.evaluatedAt), by)
      : null;
    return [breakdown, when].filter((part) => part !== null).join(' · ') || null;
  });
  protected readonly minuses = computed((): MinusMark[] => {
    const quotes = this.loaded()?.rating?.minusQuotes ?? [];
    const rules = this.chips().flatMap((chip) =>
      chip.n === undefined ? [] : [{ n: chip.n, text: chip.text }],
    );
    return minusMarks(quotes, rules);
  });
  protected readonly quoted = computed(() => new Set(this.minuses().map((mark) => mark.n)));
  protected readonly redFlags = computed(() =>
    recentRedFlags(this.company.hasValue() ? this.company.value().redFlags : [], new Date()),
  );
  private readonly companyRead = computed(() =>
    this.company.hasValue() ? this.company.value() : null,
  );
  protected readonly brief = computed(() => this.companyRead()?.shortBrief?.text || null);
  protected readonly briefSources = computed(() => this.companyRead()?.shortBrief?.sources ?? []);
  protected readonly briefSuggestions = computed(
    () => this.companyRead()?.shortBrief?.searchSuggestions ?? [],
  );
  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.companyRead()),
  );
  protected readonly interview = computed(() => {
    const style = this.companyRead()?.interviewStyle;
    return style && style !== 'unknown' ? style : null;
  });

  protected readonly facts = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy) return [];
    const names = new Map(readList(this.sources).map((s) => [s.id, s.badge?.name ?? s.id]));
    return vacancyFacts(
      { t: this.t(), f: this.i18n.formats() },
      vacancy,
      (id) => names.get(id) ?? id,
      this.placeFact(),
    );
  });

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.vacancies, this.sources, this.versions],
  );
  /** A failed company read is said where its card would be. */
  protected readonly companyFailed = failedReads(
    () => this.t().problem,
    () => [this.company],
  );
  /** The selected vacancy has a problem line of its own, in the pane. */
  protected readonly detailFailed = failedReads(
    () => this.t().problem,
    () => [this.detail],
  );

  constructor() {
    followEvaluation(this.vacancies);
    effect((onCleanup) => {
      const text = this.search();
      const timer = setTimeout(() => this.q.set(text), 300);
      onCleanup(() => clearTimeout(timer));
    });
  }

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), true);
    if (!action) return;
    event.preventDefault();
    if (action.kind === 'select') this.pick.emit(action.id);
    else void this.router.navigate(['/vacancy', action.id]);
  }
}
