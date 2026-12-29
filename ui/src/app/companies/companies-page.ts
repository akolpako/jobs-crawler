import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  signal,
} from '@angular/core';
import { form, FormField, required, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { briefsLackWebSearch } from '../api/briefs-off';
import { Company, logoAddress } from '../api/company';
import { isProblemOfType, NAME_TAKEN, problemMessage } from '../api/problem';
import { shortDay } from '../review/review-view';
import type { Catalog } from '../i18n/en';
import { statusPill } from '../shared/status-words';
import { reviewsText } from '../review/vacancy-preview/vacancy-preview';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { CompanyCard } from '../shared/company-card/company-card';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { SaveConflict } from '../shared/save-conflict/save-conflict';
import { focusWhenRendered } from '../shared/focus';
import { Confirmation } from '../shared/confirm/confirmation';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Pill, PillTone } from '../shared/pill/pill';
import { RedFlag } from '../shared/red-flag/red-flag';
import { ScreenNav, ScreenNavItem } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';
import { Toolbar } from '../shared/toolbar/toolbar';
import { WriteControl, Writes } from '../shared/writes';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';
import { formChanges, rebaseForm, toEdit, toForm } from './company-form';
import { I18n } from '../i18n/i18n';

type Filter = 'all' | 'target' | 'watch' | 'blocked';
const FILTERS: Record<Filter, (company: Company) => boolean> = {
  all: () => true,
  target: (company) => company.target !== null,
  watch: (company) => company.watch,
  blocked: (company) => company.blocked !== null,
};

/** At most so many records match the search of Merge. */
export const MERGE_MATCHES = 8;

/** The key of `Writes` for a merge of two records. */
const MERGE = 'company:merge';

interface VacancyRow {
  readonly id: string;
  readonly role: string;
  readonly status: string;
  readonly tone: PillTone;
  readonly posted: string;
}

interface CompanyRow {
  readonly name: string;
  /** `null` for the initials. */
  readonly logo: string | null;
  readonly aliases: string;
  readonly marks: readonly { text: string; tone: PillTone }[];
}

/** The address of the company's logo; `null` for the initials. */
export function logoOf(company: Company): string | null {
  return company.logo ? logoAddress(company.id) : null;
}

/** The marks of a company in the list. */
export function companyMarks(
  w: Catalog['companies']['pills'],
  company: Company,
): { text: string; tone: PillTone }[] {
  return [
    ...(company.blocked ? [{ text: w.blocked, tone: 'red' as const }] : []),
    ...(company.watch ? [{ text: w.watch, tone: 'neutral' as const }] : []),
    ...(company.target ? [{ text: w.target, tone: 'violet' as const }] : []),
  ];
}

/**
 * Companies: the list with the marks the user sets (blocked, watch, target) and the selected one with its brief,
 * red flags and the form for its aliases and marks. Two records of one company are merged here. The selected
 * company is in the query (`?id=`), so other screens link to it.
 */
@Component({
  selector: 'app-companies-page',
  imports: [
    SidePanel,
    ScreenNav,
    Sheet,
    Toolbar,
    DataTable,
    CellTemplate,
    Pill,
    CompanyAvatar,
    CompanyCard,
    LoadProblem,
    SaveConflict,
    RedFlag,
    FormField,
    RouterLink,
    WriteControl,
  ],
  templateUrl: './companies-page.html',
  styleUrl: './companies-page.css',
  host: { class: 'screen' },
})
export class CompaniesPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly router = inject(Router);
  private readonly confirmation = inject(Confirmation);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);
  private readonly writes = inject(Writes);
  protected readonly merging = computed(() => this.writes.has(MERGE));

  /** The selected company from the query. */
  readonly id = input<string>();

  protected readonly companies = this.api.companies();
  /** Read once for the page as soon as a company has no brief, so that choosing another one reads nothing. */
  private readonly evaluations = this.api.builtInRuns(() =>
    this.listed().some((company) => company.shortBrief === null),
  );
  /** Why a company has no brief; `null` when nothing stopped one, or the runs cannot be read. */
  protected readonly briefMissing = computed(() =>
    this.evaluations.hasValue() && briefsLackWebSearch(this.evaluations.value().items)
      ? this.t().shared.companyCard.noWebSearch
      : null,
  );
  /** The companies read; none while the list cannot be read, whose error the page shows instead. */
  private readonly listed = computed(() =>
    this.companies.hasValue() ? this.companies.value() : [],
  );
  protected readonly filter = signal<Filter>('all');
  protected readonly search = signal('');

  protected readonly nav = computed<ScreenNavItem[]>(() => {
    const all = this.listed();
    const read = this.companies.hasValue();
    const count = (filter: Filter) => (read ? all.filter(FILTERS[filter]).length : null);
    const w = this.t().companies.nav;
    return [
      { id: 'all', name: w.all, count: count('all') },
      { id: 'target', name: w.target, count: count('target') },
      { id: 'watch', name: w.watch, count: count('watch') },
      { id: 'blocked', name: w.blocked, count: count('blocked') },
    ];
  });

  protected readonly shown = computed(() => {
    const q = this.search().trim().toLowerCase();
    return this.listed()
      .filter(FILTERS[this.filter()])
      .filter(
        (company) =>
          q === '' ||
          [company.name, ...company.aliases].some((name) => name.toLowerCase().includes(q)),
      );
  });

  protected readonly columns = computed<readonly Column[]>(() => {
    const w = this.t().companies.columns;
    return [
      { key: 'name', header: w.company },
      { key: 'marks', header: w.marks },
    ];
  });
  protected readonly rows = computed<TableRow<CompanyRow>[]>(() =>
    this.shown().map((company) => ({
      key: company.id,
      data: {
        name: company.name,
        logo: logoOf(company),
        aliases: company.aliases.join(', '),
        marks: companyMarks(this.t().companies.pills, company),
      },
    })),
  );

  /**
   * The company of the query, else the first of all companies, so a filter or a search does not swap it. That first
   * one stays while it is listed: a list read again may order the companies differently.
   */
  protected readonly current = linkedSignal<
    { id: string | undefined; all: readonly Company[] },
    string | null
  >({
    source: () => ({ id: this.id(), all: this.listed() }),
    computation: ({ id, all }, previous) => {
      const shown = previous && previous.source.id === undefined ? previous.value : null;
      return id ?? all.find((company) => company.id === shown)?.id ?? all[0]?.id ?? null;
    },
  });
  protected readonly selected = computed(
    () => this.listed().find((company) => company.id === this.current()) ?? null,
  );

  /** The company the pane draws: one without a brief waits for the reason, so that no text changes once drawn. */
  protected readonly detail = computed(() => {
    const company = this.selected();
    const read = this.evaluations.hasValue() || this.evaluations.error() !== undefined;
    return company?.shortBrief === null && !read ? null : company;
  });

  protected readonly vacancies = this.api.companyVacancies(() => this.selected()?.id ?? null);
  protected readonly vacancyColumns = computed<readonly Column[]>(() => {
    const w = this.t().companies.columns;
    return [
      { key: 'role', header: w.vacancy },
      { key: 'status', header: w.status },
      { key: 'posted', header: w.posted, muted: true, nowrap: true },
    ];
  });
  protected readonly vacancyRows = computed<TableRow<VacancyRow>[]>(() =>
    this.vacancies.hasValue()
      ? this.vacancies.value().items.map((vacancy) => {
          const pill = statusPill(this.i18n.t().shared, vacancy.status);
          return {
            key: vacancy.id,
            data: {
              id: vacancy.id,
              role: vacancy.role,
              status: pill.text,
              tone: pill.tone,
              posted: vacancy.postedAt ? shortDay(this.i18n.formats(), vacancy.postedAt) : '—',
            },
          };
        })
      : [],
  );
  /** "50 of 61, newest first" when the company has more than one page. */
  protected readonly vacancyCount = computed(() => {
    if (!this.vacancies.hasValue()) return '';
    const { items, total } = this.vacancies.value();
    return items.length < total ? this.t().companies.someOf(items.length, total) : `${total}`;
  });

  protected readonly edit = linkedSignal(() => toForm(this.selected()));
  protected readonly editForm = form(this.edit, (path) => {
    required(path.name, { message: () => this.t().companies.needsName });
  });
  /** The name is being changed: the server keeps the saved one as an alias, unless only its case differs. */
  protected readonly renamed = computed(() => {
    const saved = this.selected()?.name.toLowerCase();
    const typed = this.edit().name.trim().toLowerCase();
    return saved !== undefined && typed !== '' && typed !== saved;
  });
  readonly unsavedChanges = unsavedChanges(() => formChanges(this.edit(), this.selected()));
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** The words of a save refused as stale; `null` once the company is read again or another one is shown. */
  protected readonly conflict = linkedSignal<string | null, string | null>({
    source: () => this.current(),
    computation: () => null,
  });
  /** The panel may be scrolled down to Merge: a new message is brought into sight. */
  private readonly revealMessage = effect(() => {
    if (!this.message()) return;
    afterNextRender(
      () =>
        this.host.nativeElement
          .querySelector('[aria-live] > .message')
          ?.scrollIntoView?.({ block: 'nearest' }),
      { injector: this.injector },
    );
  });

  protected readonly mergeWith = linkedSignal({ source: this.current, computation: () => '' });
  protected readonly mergeSearch = linkedSignal({ source: this.current, computation: () => '' });
  /** Other records whose name or alias holds the text, the picked one first; none before something is typed. */
  private readonly mergeFound = computed(() => {
    const q = this.mergeSearch().trim().toLowerCase();
    const picked = this.mergeWith();
    return this.listed()
      .filter((company) => company.id !== this.current())
      .filter(
        (company) =>
          company.id === picked ||
          (q !== '' &&
            [company.name, ...company.aliases].some((name) => name.toLowerCase().includes(q))),
      )
      .sort((a, b) => Number(b.id === picked) - Number(a.id === picked));
  });
  protected readonly mergeOptions = computed(() => this.mergeFound().slice(0, MERGE_MATCHES));
  protected readonly mergeMore = computed(() =>
    Math.max(0, this.mergeFound().length - MERGE_MATCHES),
  );
  protected readonly mergeName = computed(
    () => this.listed().find((company) => company.id === this.mergeWith())?.name ?? '',
  );

  protected readonly adding = signal({ name: '' });
  /**
   * The refusal of Add, shown by its field and not in the pane of the selected company. It goes once the
   * user edits the name or picks another company, so it never stands for a value no longer there.
   */
  protected readonly addError = linkedSignal<unknown, string | null>({
    source: () => [this.adding().name, this.current()],
    computation: () => null,
  });
  protected readonly addForm = form(this.adding, (path) => {
    required(path.name);
  });

  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.selected()),
  );
  protected readonly logoOf = logoOf;
  protected day(at: string): string {
    return this.i18n.formats().date(at);
  }

  protected readonly loadError = computed(() => {
    const error = this.companies.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected choose(id: string): void {
    this.message.set(null);
    void this.router.navigate(['/companies'], { queryParams: { id } });
  }

  protected save(event: Event): void {
    event.preventDefault();
    const company = this.selected();
    if (!company) return;
    submit(this.editForm, async () => {
      this.message.set(null);
      this.conflict.set(null);
      try {
        this.replace(await this.api.saveCompany(company.id, toEdit(this.edit(), company.version)));
        this.editForm().reset();
        this.message.set({
          kind: 'ok',
          text: this.t().companies.saved,
        });
      } catch (error) {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          // A taken name is named by the server's detail, in the main language, and the input stays to be fixed;
          // any other 409 is a stale version, which the user reads again without losing the input.
          if (isProblemOfType(error, NAME_TAKEN)) {
            this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
            return;
          }
          this.conflict.set(this.t().companies.conflict);
          return;
        }
        this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
      }
    });
  }

  /** Reads the stored companies and puts the user's unsaved changes of the shown one back on top. */
  protected async reloadKeeping(): Promise<void> {
    let stored: Company[];
    try {
      stored = await this.api.readCompanies();
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    const was = this.selected();
    if (!was) return;
    const now = stored.find((company) => company.id === was.id);
    if (!now) {
      this.conflict.set(this.t().companies.gone);
      return;
    }
    const rebased = rebaseForm(was, this.edit(), now);
    this.companies.value.set(stored);
    this.edit.set(rebased);
    this.conflict.set(null);
    const words = this.t().settings;
    const changed = formChanges(rebased, now) > 0;
    this.message.set({ kind: 'ok', text: changed ? words.rebased : words.alreadyStored });
    focusWhenRendered(this.injector, () =>
      this.host.nativeElement.querySelector<HTMLElement>('[aria-live] > .message'),
    );
  }

  /** Merges the picked record into the selected company once the user agreed with both named. */
  protected merge(): Promise<void> {
    // One merge at a time, whatever company is shown: each takes a record out of the list.
    return this.writes.run(MERGE, () => this.askAndMerge());
  }

  private async askAndMerge(): Promise<void> {
    const company = this.selected();
    const other = this.mergeWith();
    if (!company || !other) return;
    const name = this.listed().find((c) => c.id === other)?.name ?? other;
    const w = this.t().companies;
    const question = {
      title: w.mergeTitle(name, company.name),
      text: w.mergeText(name, company.name),
      confirm: w.merge,
    };
    if (!(await this.confirmation.ask(question))) return;
    await this.api.mergeCompany(company.id, other).then(
      (merged) => {
        this.companies.value.update((all) =>
          all.filter((c) => c.id !== other).map((c) => (c.id === merged.id ? merged : c)),
        );
        this.mergeWith.set('');
        this.mergeSearch.set('');
        this.vacancies.reload();
        this.message.set({ kind: 'ok', text: w.merged(name, merged.name) });
      },
      (error: unknown) =>
        this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) }),
    );
  }

  protected add(event: Event): void {
    event.preventDefault();
    submit(this.addForm, async () => {
      this.message.set(null);
      this.addError.set(null);
      try {
        const company = await this.api.createCompany(
          toEdit({ ...toForm(null), name: this.adding().name }),
        );
        this.companies.value.update((all) => [...all, company]);
        this.adding.set({ name: '' });
        this.addForm().reset();
        this.choose(company.id);
      } catch (error) {
        this.addError.set(problemMessage(error, this.t().problem));
      }
    });
  }

  protected chooseFilter(id: string): void {
    this.filter.set(id as Filter);
  }

  private replace(company: Company): void {
    this.companies.value.update((all) => all.map((c) => (c.id === company.id ? company : c)));
  }
}
