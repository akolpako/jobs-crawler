import { PlaceName } from '../shared/place/place';
import { CompanyLogos } from '../api/company-logos';
import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { keyLabel } from '../shared/key-label';
import { VacancyDetail } from '../api/vacancy';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHints } from '../shared/key-hints/key-hints';
import { Kv, KvPair } from '../shared/kv/kv';
import { Pager } from '../shared/pager/pager';
import { PickItem, PickList } from '../shared/pick-list/pick-list';
import { Quote } from '../shared/quote/quote';
import { Sheet } from '../shared/sheet/sheet';
import { byBuiltIn, decidedBy, filterQuotes, quoteCite, rulesBadge } from '../shared/status-words';
import { VacancyText } from '../shared/vacancy-text/vacancy-text';
import { shortDay } from '../review/review-view';
import { markChip, markLabel } from '../vacancy/vacancy-view';
import { CriteriaVersion } from '../api/criteria';
import { followEvaluation } from './follow-evaluation';
import { currentOf, listAction, vacancyKeys } from './list-keys';
import type { Catalog } from '../i18n/en';
import { Formats, I18n } from '../i18n/i18n';

/**
 * Vacancies a hard rule took out, all or of one criterion: a list and the selected one with the quote the filter
 * rests on, marked in the text. "Return to the queue" sends one back to the filters.
 */
@Component({
  selector: 'app-filtered-view',
  imports: [
    PlaceName,
    Sheet,
    PickList,
    Pager,
    EmptyState,
    CompanyAvatar,
    Quote,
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
            <h2>{{ criterion() ? label(criterion()!) : t().evaluate.nav.filtered }}</h2>
            <p>{{ t().evaluate.filtered.lead }}</p>
          </div>
        </div>
        <div aria-live="polite">
          @if (message(); as note) {
            <p class="message" [class]="'notice-' + note.kind">{{ note.text }}</p>
          }
        </div>
        @if (vacancies.hasValue()) {
          @let result = vacancies.value();
          @if (result.items.length > 0) {
            <app-pick-list
              [label]="t().evaluate.filtered.list"
              [items]="rows()"
              [current]="current()"
              (picked)="pick.emit($event)"
            />
            <app-pager
              [(page)]="page"
              [size]="result.size"
              [total]="result.total"
              [label]="t().evaluate.pages"
            />
          } @else {
            <div class="list-empty">
              <app-empty-state
                [title]="t().evaluate.filtered.emptyTitle"
                [text]="t().evaluate.filtered.emptyText"
              />
            </div>
          }
        } @else if (vacancies.error()) {
          <p class="notice-error message" role="alert">{{ loadError() }}</p>
        } @else {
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
            @if (vacancy.status === 'filtered') {
              <button
                type="button"
                class="btn primary"
                [disabled]="returning()"
                (click)="returnToQueue(vacancy.id)"
              >
                {{ t().evaluate.filtered.returnToQueue }}
              </button>
            }
            <a class="btn" [routerLink]="['/vacancy', vacancy.id]"
              >{{ t().evaluate.open }} <kbd>o</kbd></a
            >
          </div>
          @if (quotes().length > 0) {
            <section>
              <h4>{{ t().evaluate.filtered.why }}</h4>
              @for (rule of quotes(); track rule.criterion) {
                <app-quote
                  [text]="rule.quote"
                  [cite]="quoteCite(rule.criterion, vacancy.filter?.step)"
                />
              }
            </section>
          }
          <section>
            <app-kv [pairs]="facts()" />
          </section>
          <section>
            <h4>{{ t().evaluate.vacancyText }}</h4>
            <app-vacancy-text
              [text]="vacancy.text"
              [quotes]="quoteTexts()"
              [translation]="vacancy.translation"
            />
          </section>
        } @else if (current()) {
          <p class="note" role="status">{{ t().common.loading }}</p>
        } @else {
          <p class="pane-empty">{{ t().evaluate.filtered.pick }}</p>
        }
      </div>
      <app-key-hints keys [hints]="keys()" />
    </app-sheet>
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

  constructor() {
    followEvaluation(this.vacancies);
  }
  private readonly ids = computed(() => this.items().map((item) => item.id));
  protected readonly current = computed(() => currentOf(this.ids(), this.selected()));
  protected readonly detail = this.api.vacancy(this.current);
  private readonly sources = this.api.sources();
  private readonly versions = this.api.criteriaVersions();
  /** The version the selected vacancy was judged by: its rules explain the marks. */
  private readonly version = computed(() => {
    const number = this.detail.hasValue() ? this.detail.value().criteriaVersion : null;
    return this.versions.value().find((version) => version.version === number) ?? null;
  });

  protected readonly returning = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  protected readonly label = keyLabel;
  protected quoteCite(criterion: string, step: 'filter' | 'rating' | undefined): string {
    return quoteCite(this.i18n.t().shared, criterion, step);
  }
  protected readonly keys = computed(() => vacancyKeys(this.t().evaluate.keys));

  protected readonly rows = computed<PickItem[]>(() =>
    this.items().map((vacancy) => ({
      key: vacancy.id,
      role: vacancy.role,
      company: vacancy.company,
      logo: this.logos.logo(vacancy.companyId),
      location: vacancy,
      pill: rulesBadge(this.i18n.t().shared, vacancy.rules),
      tone: 'warn',
      date: shortDay(this.i18n.formats(), vacancy.postedAt),
    })),
  );

  /** The quotes of the selected vacancy's rules, one per rule. */
  protected readonly quotes = computed(() =>
    this.detail.hasValue() ? filterQuotes(this.detail.value().filter) : [],
  );
  protected readonly quoteTexts = computed(() => this.quotes().map((rule) => rule.quote));

  protected readonly facts = computed<KvPair[]>(() => {
    if (!this.detail.hasValue()) return [];
    const vacancy = this.detail.value();
    const names = new Map(this.sources.value().map((s) => [s.id, s.badge?.name ?? s.id]));
    const t = this.t();
    return [
      rulesFact(t, vacancy.filter?.rules ?? []),
      {
        label: t.evaluate.filtered.decidedBy,
        value: decidedBy(t.shared, vacancy.filter, byBuiltIn(vacancy, 'filtered')),
      },
      ...marksFact(t, vacancy, this.version()),
      ...evaluatedFact(t, this.i18n.formats(), vacancy),
      ...criteriaFact(t, vacancy.criteriaVersion, this.criteriaVersion()),
      {
        label: t.evaluate.source,
        value: vacancy.sources.map((ref) => names.get(ref.source) ?? ref.source).join(', '),
      },
    ];
  });

  protected readonly loadError = computed(() => {
    const error = this.vacancies.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected async returnToQueue(id: string): Promise<void> {
    this.returning.set(true);
    this.message.set(null);
    try {
      const vacancy = await this.api.setStatus(id, { status: 'fetched' });
      this.message.set({
        kind: 'ok',
        text: this.t().evaluate.filtered.backInQueue(vacancy.role),
      });
      this.vacancies.reload();
      this.pipeline.reload();
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
    } finally {
      this.returning.set(false);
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

function rulesFact(t: Catalog, rules: readonly { readonly criterion: string }[]): KvPair {
  const w = t.evaluate.filtered;
  return {
    label: rules.length > 1 ? w.rules : w.rule,
    value:
      rules.length > 0 ? rules.map((rule) => keyLabel(rule.criterion)).join(', ') : w.unknownRule,
  };
}

function marksFact(t: Catalog, vacancy: VacancyDetail, version: CriteriaVersion | null): KvPair[] {
  if (vacancy.marks.length === 0) return [];
  return [
    {
      label: t.evaluate.filtered.marks,
      value: vacancy.marks.map((mark) => markLabel(mark, version)).join(', '),
      chips: vacancy.marks.map((mark) => markChip(t.shared, mark, version)),
    },
  ];
}

function evaluatedFact(t: Catalog, f: Formats, vacancy: VacancyDetail): KvPair[] {
  return vacancy.evaluatedAt
    ? [{ label: t.evaluate.filtered.evaluated, value: f.dateTime(vacancy.evaluatedAt) }]
    : [];
}

/** The criteria version the vacancy was judged by, and whether a newer one is active. */
function criteriaFact(t: Catalog, version: number | null, active: number | null): KvPair[] {
  if (version === null) return [];
  const w = t.evaluate;
  const older = active !== null && version < active;
  return [{ label: w.criteria, value: older ? w.olderVersion(version) : w.version(version) }];
}
