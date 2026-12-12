import { PlaceName } from '../shared/place/place';
import { CompanyLogos } from '../api/company-logos';
import {
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { CriteriaVersion } from '../api/criteria';
import { WATCH_LIST } from '../api/review';
import { problemMessage } from '../api/problem';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHints } from '../shared/key-hints/key-hints';
import { Kv, KvPair } from '../shared/kv/kv';
import { Pager } from '../shared/pager/pager';
import { PickItem, PickList } from '../shared/pick-list/pick-list';
import { RatingWhy } from '../shared/rating-why/rating-why';
import { RedFlag } from '../shared/red-flag/red-flag';
import { Sheet } from '../shared/sheet/sheet';
import { byBuiltIn, statusPill } from '../shared/status-words';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { MinusMark, minusMarks, VacancyText } from '../shared/vacancy-text/vacancy-text';
import { shortDay } from '../review/review-view';
import { ratingBreakdown, ratingChips, recentRedFlags } from '../vacancy/vacancy-view';
import { groupName } from './group-name';
import { followEvaluation } from './follow-evaluation';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import { I18n } from '../i18n/i18n';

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
 * Vacancies that passed the filters with the score the server counted and its band, all or of one band, as a list;
 * the pane shows why the selected one is in its band: the score and its parts, the chips, the agent's summary, the
 * company's red flags and the text with the quotes of the minuses marked.
 */
@Component({
  selector: 'app-rated-view',
  imports: [
    PlaceName,
    Sheet,
    Toolbar,
    PickList,
    Pager,
    EmptyState,
    CompanyAvatar,
    RatingWhy,
    RedFlag,
    Kv,
    VacancyText,
    RouterLink,
    KeyHints,
  ],
  template: `
    <app-sheet variant="split" [stackPane]="true" [paneLabel]="t().evaluate.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ group() ? groupName() : t().evaluate.nav.rated }}</h2>
            <p>{{ rule() }}</p>
          </div>
        </div>
        <app-toolbar
          [segments]="segments()"
          [selected]="segment()"
          (selectedChange)="segment.set($event)"
          [(search)]="search"
          [searchLabel]="t().evaluate.rated.search"
        />
        @if (error(); as message) {
          <p class="notice-error message" role="alert">{{ message }}</p>
        }
        @if (vacancies.hasValue()) {
          @let result = vacancies.value();
          @if (result.items.length > 0) {
            <app-pick-list
              [label]="t().evaluate.rated.list"
              [items]="rows()"
              [current]="current()"
              (picked)="pick.emit($event)"
            />
            <app-pager
              [(page)]="page"
              [size]="result.size"
              [total]="result.total"
              [label]="t().evaluate.pages"
              [order]="group() ? t().evaluate.rated.highestFirst : t().evaluate.rated.newestFirst"
            />
          } @else {
            <div class="list-empty">
              <app-empty-state
                [title]="t().evaluate.rated.emptyTitle"
                [text]="t().evaluate.rated.emptyText"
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
          @if (vacancy.rating; as rating) {
            <section>
              <app-rating-why
                [title]="t().review.why(bandName(t(), rating.group), rating.group)"
                [note]="paneRule()"
                [score]="rating.score"
                [band]="rating.group"
                [breakdown]="breakdown()"
                [chips]="chips()"
                [quoted]="quoted()"
                (reveal)="text()?.reveal($event)"
              />
              @for (flag of redFlags(); track $index) {
                <app-red-flag [fact]="flag.fact" [source]="flag.source" [date]="flag.date" />
              }
            </section>
            @if (rating.summary) {
              <section>
                <h4>
                  {{ t().evaluate.rated.summary
                  }}<small>{{
                    ratedByBuiltIn() ? t().evaluate.rated.byBuiltIn : t().evaluate.rated.byAgent
                  }}</small>
                </h4>
                <p class="summary">{{ rating.summary }}</p>
              </section>
            }
          }
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          <section>
            <h4>{{ t().evaluate.vacancyText }}</h4>
            <app-vacancy-text
              [text]="vacancy.text"
              [minuses]="minuses()"
              [translation]="vacancy.translation"
            />
          </section>
        } @else if (current()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        } @else {
          <p class="pane-empty">{{ t().evaluate.rated.pick }}</p>
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>
  `,
  styleUrl: './evaluate.css',
  styles: `
    app-red-flag {
      display: block;
      margin-top: 12px;
    }
    .summary {
      margin: 0;
      max-width: 68ch;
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
    group: this.group() ?? '',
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
  private readonly loaded = computed(() => (this.detail.hasValue() ? this.detail.value() : null));
  protected readonly ratedByBuiltIn = computed(() => {
    const vacancy = this.loaded();
    return vacancy !== null && byBuiltIn(vacancy, 'new');
  });
  protected readonly company = this.api.company(() => this.loaded()?.companyId ?? null);
  private readonly versions = this.api.criteriaVersions();
  private readonly sources = this.api.sources();
  protected readonly text = viewChild(VacancyText);

  protected readonly segments = computed<readonly Segment[]>(() => {
    const w = this.t().evaluate.rated.segments;
    return [
      { id: 'all', label: w.all },
      { id: 'new', label: w.new },
      { id: 'decided', label: w.decided },
    ];
  });

  /** The newest version: its bands name the rule of a band in the list head. */
  private readonly latest = computed(() =>
    this.versions
      .value()
      .reduce<CriteriaVersion | null>((top, v) => (top && top.version > v.version ? top : v), null),
  );
  /** The version the selected vacancy was rated by. */
  private readonly version = computed(() => {
    const number = this.loaded()?.criteriaVersion;
    return this.versions.value().find((version) => version.version === number) ?? null;
  });

  protected readonly rule = computed(() => {
    const group = this.group();
    const w = this.t().evaluate.rated;
    if (group === WATCH_LIST) return w.watchRule;
    const band = group ? bandRule(this.t().shared.score.range, this.latest(), group) : null;
    return band ? w.bandRule(band) : w.allRule;
  });
  protected readonly paneRule = computed(() => {
    const rating = this.loaded()?.rating;
    return rating ? bandRule(this.i18n.t().shared.score.range, this.version(), rating.group) : null;
  });

  protected readonly rows = computed<PickItem[]>(() =>
    this.items().map((vacancy) => {
      const pill = statusPill(this.i18n.t().shared, vacancy.status);
      return {
        key: vacancy.id,
        role: vacancy.role,
        company: vacancy.company,
        logo: this.logos.logo(vacancy.companyId),
        location: vacancy,
        pill: pill.text,
        tone: pill.tone,
        date: shortDay(this.i18n.formats(), vacancy.postedAt),
        ...(vacancy.score !== null && vacancy.group
          ? { score: { value: vacancy.score, band: vacancy.group } }
          : {}),
      };
    }),
  );

  protected readonly chips = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingChips(this.i18n.t().shared, vacancy, this.version()) : [];
  });
  protected readonly breakdown = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingBreakdown(this.i18n.t().shared, vacancy, this.version()) : null;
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

  protected readonly facts = computed<KvPair[]>(() => {
    const vacancy = this.loaded();
    if (!vacancy) return [];
    const names = new Map(this.sources.value().map((s) => [s.id, s.badge?.name ?? s.id]));
    const w = this.t().evaluate;
    return [
      { label: w.rated.now, value: statusPill(this.t().shared, vacancy.status).text },
      ...(vacancy.evaluatedAt
        ? [{ label: w.rated.rated, value: this.i18n.formats().dateTime(vacancy.evaluatedAt) }]
        : []),
      ...(vacancy.criteriaVersion !== null
        ? [{ label: w.criteria, value: w.version(vacancy.criteriaVersion) }]
        : []),
      {
        label: w.source,
        value: vacancy.sources.map((ref) => names.get(ref.source) ?? ref.source).join(', '),
      },
    ];
  });

  protected readonly error = computed(() => {
    const error = this.vacancies.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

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
