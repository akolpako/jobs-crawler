import { WriteControl } from '../shared/writes';
import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  ElementRef,
  Injector,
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
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { VacancyDetail, VacancySummary } from '../api/vacancy';
import type { Catalog } from '../i18n/en';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay } from '../review/review-view';
import { focusWhenRendered } from '../shared/focus';
import { Chip, ChipText } from '../shared/chip/chip';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Fact, FactGrid } from '../shared/fact-grid/fact-grid';
import { KeyHints } from '../shared/key-hints/key-hints';
import { keyLabel } from '../shared/key-label';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Pager } from '../shared/pager/pager';
import { PlaceName } from '../shared/place/place';
import { Quote } from '../shared/quote/quote';
import { Sheet } from '../shared/sheet/sheet';
import { chipText } from '../shared/score/score';
import {
  byBuiltIn,
  decidedBy,
  filteredByCard,
  filterQuotes,
  namesBadge,
} from '../shared/status-words';
import { Tip } from '../shared/tip/tip';
import { VacancyText } from '../shared/vacancy-text/vacancy-text';
import { markChip } from '../vacancy/vacancy-view';
import { EvalList, EvalRow } from './eval-list';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { followEvaluation } from './follow-evaluation';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import { phoneWidth } from './phone';
import { shownOnce } from '../shared/shown-once';

/**
 * Vacancies a hard rule took out, all or of one rule, as Review's rows; the pane says why once: a chip of what was
 * found, or of the rule, with the rule in the bubble, the sentence it rests on, then the facts and the text with that
 * sentence marked.
 * "Return to the queue" sends one back to the filters.
 */
@Component({
  selector: 'app-filtered-view',
  imports: [
    NgTemplateOutlet,
    Sheet,
    EvalList,
    Pager,
    EmptyState,
    LoadProblem,
    CompanyAvatar,
    Chip,
    Quote,
    FactGrid,
    PlaceName,
    Tip,
    VacancyText,
    KeyHints,
    StageProblems,
    RouterLink,
    WriteControl,
  ],
  template: `
    <app-sheet variant="split" [stackPane]="!phone()" [paneLabel]="t().evaluate.pane">
      <div list>
        <div class="screen-head">
          <div>
            <h2>{{ criterion() ? ruleName(criterion()!) : t().evaluate.nav.filtered }}</h2>
          </div>
        </div>
        @if (ready()) {
          <app-stage-problems stage="evaluate" />
          <div aria-live="polite">
            @if (message(); as note) {
              <p #line class="message" tabindex="-1" [class]="'notice-' + note.kind">
                {{ note.text }}
              </p>
            }
          </div>
          @if (failed.message(); as text) {
            <app-load-problem class="message" [text]="text" (retried)="failed.retry()" />
          }
          @if (vacancies.hasValue()) {
            @let result = vacancies.value();
            @if (result.items.length > 0) {
              <app-eval-list
                [label]="t().evaluate.filtered.list"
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
                <app-empty-state
                  [title]="t().evaluate.filtered.emptyTitle"
                  [text]="t().evaluate.filtered.emptyText"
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
              <p>{{ vacancy.company ?? t().shared.hiddenEmployer }}</p>
            </div>
          </div>
          <div class="actions">
            @if (vacancy.status === 'filtered') {
              <button
                type="button"
                class="btn"
                [appWrite]="returning()"
                (click)="returnToQueue(vacancy.id)"
              >
                {{ t().evaluate.filtered.returnToQueue }}
              </button>
            }
            <a class="btn" [routerLink]="['/vacancy', vacancy.id]"
              >{{ t().evaluate.open }} <kbd aria-hidden="true">o</kbd></a
            >
          </div>
          <section>
            <h4>{{ t().evaluate.filtered.why }}</h4>
            @if (byCard()) {
              <p class="note">{{ t().shared.filter.cardNote }}</p>
            }
            <div class="chips">
              @for (chip of ruleChips(); track $index) {
                <app-chip kind="minus" [text]="chip.text" [hint]="chip.hint" touch />
              }
            </div>
            @for (rule of quotes(); track rule.criterion) {
              <app-quote [text]="rule.quote" />
            }
            @if (markChips().length > 0) {
              <div class="chips">
                @for (chip of markChips(); track $index) {
                  <app-chip [kind]="chip.kind" [text]="chip.text" [hint]="chip.hint" touch />
                }
              </div>
            }
          </section>
          <section>
            <app-fact-grid [facts]="facts()" [inline]="phone()" />
          </section>
          <section>
            <h4>{{ t().evaluate.vacancyText }}</h4>
            <app-vacancy-text
              [text]="vacancy.text"
              [emptyText]="byCard() ? t().shared.filter.textNotLoaded : null"
              [quotes]="quoteTexts()"
              [translation]="vacancy.translation"
            />
          </section>
          <ng-template #placeFact>
            <app-place [location]="vacancy" mode="fact" />
          </ng-template>
          <ng-template #filteredFact>
            <span class="dotted" [appTip]="filteredTip()" tipReach>{{ filteredDay() }}</span>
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
  host: { '(document:keydown)': 'onKey($event)' },
})
export class FilteredView {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly logos = inject(CompanyLogos);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly injector = inject(Injector);
  private readonly line = viewChild<ElementRef<HTMLElement>>('line');
  protected readonly phone = phoneWidth();

  /** A hard rule key; `null` for every one. */
  readonly criterion = input<string | null>(null);
  /** The active criteria version, to tell an older one. */
  readonly criteriaVersion = input<number | null>(null);
  /** The vacancy selected in the query; the first row when absent or not on this page. */
  readonly selected = input<string | null>(null);
  /** The id of the row to select. */
  readonly pick = output<string>();

  protected readonly page = linkedSignal({ source: this.criterion, computation: () => 0 });
  protected readonly vacancies = this.api.vacancies(() => ({
    status: ['filtered'],
    criterion: this.criterion() ?? '',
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
  private readonly sources = this.api.sources();
  private readonly versions = this.api.criteriaVersions();
  /** The versions of the criteria; none when they cannot be read, so the rules are named by their keys. */
  private readonly knownVersions = computed(() => readList(this.versions));
  /** The version the selected vacancy was judged by: its rules explain the chips and marks. */
  private readonly version = computed<CriteriaVersion | null>(() => {
    const number = this.detail.hasValue() ? this.detail.value().criteriaVersion : null;
    return this.knownVersions().find((version) => version.version === number) ?? null;
  });
  /** The newest version: its labels name the rules in the list. */
  private readonly latest = computed(() =>
    this.knownVersions().reduce<CriteriaVersion | null>(
      (top, v) => (top && top.version > v.version ? top : v),
      null,
    ),
  );

  /** The list and, on a phone, the pane under its first row come together, so nothing moves when they answer. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      (this.vacancies.error() !== undefined ||
        (this.vacancies.hasValue() &&
          (this.current() === null || this.detail.hasValue() || !!this.detail.error()))),
  );

  protected readonly returning = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  protected readonly keys = computed(() => vacancyKeys(this.t().evaluate.keys));
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');
  private readonly filteredFact = viewChild<TemplateRef<unknown>>('filteredFact');

  constructor() {
    followEvaluation(this.vacancies);
  }

  /** The name of a hard rule as the criteria call it; the key in words for one they no longer have. */
  protected ruleName(key: string): string {
    return this.latest()?.hardRules.find((rule) => rule.key === key)?.label ?? keyLabel(key);
  }

  protected readonly rows = computed<EvalRow[]>(() => {
    const f = this.i18n.formats();
    return this.items().map((vacancy) => ({
      key: vacancy.id,
      role: vacancy.role,
      company: vacancy.company,
      logo: this.logos.logo(vacancy.companyId),
      location: vacancy,
      date: shortDay(f, vacancy.postedAt),
      pills: this.rowTexts(vacancy).map((text) => ({ text, tone: 'warn' as const })),
    }));
  });

  /**
   * What the pills of a row say: what was found for each rule, else its name. A list of one rule does not repeat the
   * rule on every row, so there only a finding is said. Two findings take a pill each, not to be cut.
   */
  private rowTexts(vacancy: VacancySummary): string[] {
    const found = vacancy.rulesFound;
    const only = this.criterion();
    if (only !== null) return found[only] ? [found[only]] : [];
    const names = vacancy.rules.map((key) => found[key] ?? this.ruleName(key));
    const apart = names.length === 2 && Object.keys(found).length > 0;
    return apart ? names : [namesBadge(this.t().shared, names)];
  }

  /** One chip per rule that took the vacancy out: what was found, else its name; the rule itself in the bubble. */
  protected readonly ruleChips = computed<ChipText[]>(() => {
    if (!this.detail.hasValue()) return [];
    const rules = this.detail.value().filter?.rules ?? [];
    const version = this.version();
    const w = this.t().evaluate.filtered;
    if (rules.length === 0) return [{ kind: 'minus', text: w.unknownRule }];
    return rules.map((rule) => {
      const known = version?.hardRules.find((item) => item.key === rule.criterion);
      const name = known?.label ?? keyLabel(rule.criterion);
      return {
        kind: 'minus',
        text: chipText({ label: name, text: name }, rule.found),
        hint: known?.fail ? w.ruleTip(name, known.fail) : name,
      };
    });
  });
  protected readonly markChips = computed<ChipText[]>(() => {
    if (!this.detail.hasValue()) return [];
    const version = this.version();
    return this.detail.value().marks.map((mark) => markChip(this.t().shared, mark, version));
  });

  protected readonly byCard = computed(
    () => this.detail.hasValue() && filteredByCard(this.detail.value().filter),
  );
  /** The quotes of the selected vacancy's rules, one per rule. */
  protected readonly quotes = computed(() =>
    this.detail.hasValue() ? filterQuotes(this.detail.value().filter) : [],
  );
  protected readonly quoteTexts = computed(() => this.quotes().map((rule) => rule.quote));

  protected readonly filteredDay = computed(() => {
    const at = this.detail.hasValue() ? this.detail.value().evaluatedAt : null;
    return at ? shortDay(this.i18n.formats(), at) : '';
  });
  /** When and by whom, and the criteria version, in the bubble of the day. */
  protected readonly filteredTip = computed(() => {
    if (!this.detail.hasValue()) return '';
    const vacancy = this.detail.value();
    const t = this.t();
    const parts = [
      vacancy.evaluatedAt ? this.i18n.formats().dateTime(vacancy.evaluatedAt) : null,
      decidedBy(t.shared, vacancy.filter, byBuiltIn(vacancy, 'filtered')),
      vacancy.criteriaVersion !== null ? t.evaluate.version(vacancy.criteriaVersion) : null,
    ];
    return parts.filter((part) => part !== null).join(' · ');
  });

  protected readonly facts = computed<Fact[]>(() => {
    if (!this.detail.hasValue()) return [];
    const vacancy = this.detail.value();
    const t = this.t();
    return [
      ...(vacancy.city || vacancy.places.length > 0
        ? [
            {
              label: t.review.facts.location,
              value: vacancy.city ?? '',
              template: this.placeFact(),
            },
          ]
        : []),
      ...(vacancy.evaluatedAt
        ? [
            {
              label: t.evaluate.filtered.filteredOn,
              value: this.filteredDay(),
              template: this.filteredFact(),
            },
          ]
        : []),
      ...olderCriteria(t, vacancy, this.criteriaVersion()),
      ...sourceFacts(t, vacancy, this.sourceNames()),
    ];
  });
  private readonly sourceNames = computed(
    () => new Map(readList(this.sources).map((s) => [s.id, s.badge?.name ?? s.id])),
  );

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.vacancies, this.sources, this.versions],
  );
  /** The selected vacancy has a problem line of its own, in the pane. */
  protected readonly detailFailed = failedReads(
    () => this.t().problem,
    () => [this.detail],
  );

  protected openVacancy(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected async returnToQueue(id: string): Promise<void> {
    if (this.returning()) return;
    this.returning.set(true);
    this.message.set(null);
    try {
      const vacancy = await this.api.setStatus(id, { status: 'fetched' });
      const w = this.t().evaluate.filtered;
      // With no text it goes back to the collection, not to the filters.
      const back = vacancy.status === 'discovered' ? w.backToCollect : w.backInQueue;
      this.message.set({ kind: 'ok', text: back(vacancy.role) });
      this.vacancies.reload();
      this.pipeline.reload();
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
    } finally {
      this.returning.set(false);
      // The button leaves with the vacancy: the line that says what happened takes the focus.
      focusWhenRendered(this.injector, () => this.line()?.nativeElement ?? null);
    }
  }

  protected onKey(event: KeyboardEvent): void {
    const action = listAction(event, this.ids(), this.current(), true);
    if (!action) return;
    event.preventDefault();
    if (action.kind === 'select') this.pick.emit(action.id);
    else this.openVacancy(action.id);
  }
}

/** The criteria version, only when the vacancy was judged by an older one than the active. */
function olderCriteria(t: Catalog, vacancy: VacancyDetail, active: number | null): Fact[] {
  const version = vacancy.criteriaVersion;
  if (version === null || active === null || version >= active) return [];
  return [{ label: t.evaluate.criteria, value: t.evaluate.olderVersion(version) }];
}

/** The site of the vacancy, then the others it was seen on, each a link to its posting. */
export function sourceFacts(
  t: Catalog,
  vacancy: Pick<VacancyDetail, 'sources'>,
  names: ReadonlyMap<string, string>,
): Fact[] {
  return vacancy.sources.map((source, i) => ({
    label: i === 0 ? t.review.facts.source : t.review.facts.alsoOn,
    value: names.get(source.source) ?? source.source,
    href: source.url,
  }));
}
