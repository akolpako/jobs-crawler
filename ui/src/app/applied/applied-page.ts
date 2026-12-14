import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { Router } from '@angular/router';
import {
  Application,
  ApplicationPage,
  ApplicationQuery,
  ApplicationSegment,
} from '../api/application';
import { CompanyLogos } from '../api/company-logos';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { SEARCH_DEBOUNCE_MS } from '../collect/raw-page';
import { isoDay } from '../digest/digest-page';
import { currentOf } from '../evaluate/list-keys';
import { phoneWidth } from '../evaluate/phone';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHint, KeyHints } from '../shared/key-hints/key-hints';
import { I18n } from '../i18n/i18n';
import { ignoredKey } from '../shared/keys';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Pager } from '../shared/pager/pager';
import { Pill, PillTone } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';
import { Tip } from '../shared/tip/tip';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { AppliedPane } from './applied-pane/applied-pane';
import { RegisterDialog } from './register-dialog/register-dialog';
import {
  emptyText,
  lastActivity,
  reminderPill,
  rowStatusPill,
  segmentHints,
  when,
} from './applied-view';

/** The zone of the pipeline on a server without settings, as there. */
const DEFAULT_ZONE = 'UTC';

const SEGMENTS: readonly ApplicationSegment[] = ['open', 'follow_up', 'closed', 'all'];

/** An application in the table. */
export interface AppliedRow {
  readonly role: string;
  readonly company: string;
  /** The company's logo; `null` for the initials. */
  readonly logo: string | null;
  /** `6 Nov`, `today`: in its column, and after the company on a narrow screen. */
  readonly applied: string;
  /** `null` for Applied, which is not printed. */
  readonly status: { readonly text: string; readonly tone: PillTone } | null;
  /** Follow up or No answer; `null` for none. */
  readonly reminder: { readonly text: string; readonly tone: PillTone } | null;
  /** The last thing that happened; empty when nothing did. */
  readonly what: string;
  /** Its day and the quiet days; empty for none. */
  readonly when: string;
}

/**
 * The applications sent, in pages of the server, newest sent first: segments with counts, a search and the pane of
 * the selected one. The selected application is in the query (`?id=`); one the screen must show, `?id=` on opening or
 * `?vacancy=` from Prepare, is asked for with the page that holds it (`around`), and the segment and search follow
 * the answer. The screen counts nothing itself.
 */
@Component({
  selector: 'app-applied-page',
  imports: [
    NgTemplateOutlet,
    Sheet,
    LoadProblem,
    Tip,
    Toolbar,
    DataTable,
    CellTemplate,
    CompanyAvatar,
    Pill,
    Pager,
    EmptyState,
    KeyHints,
    AppliedPane,
    RegisterDialog,
  ],
  templateUrl: './applied-page.html',
  styleUrl: './applied-page.css',
  host: { class: 'screen no-side', '(document:keydown)': 'onKey($event)' },
})
export class AppliedPage {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  private readonly logos = inject(CompanyLogos);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** The selected application, from the query; the first row when absent or unknown. */
  readonly id = input<string>();
  /** A vacancy whose application to show, from Prepare; the address then takes its `?id=`. */
  readonly vacancy = input<string>();

  protected readonly segment = signal<ApplicationSegment>('open');
  /** What is typed in the search; `q` follows it after a pause. */
  protected readonly search = signal('');
  private readonly q = signal('');
  protected readonly page = signal(0);
  /**
   * The page that holds an application the address names but the page shown does not hold, asked until the user
   * moves on; `null` for a page by number. An unknown one is asked once: the answer does not change the address.
   */
  private readonly anchor = linkedSignal<
    { vacancy?: string; id?: string },
    ApplicationQuery | null
  >({
    source: () => ({ vacancy: this.vacancy(), id: this.id() }),
    computation: (asked, previous) => {
      const shown = { segment: this.segment(), q: this.q() };
      if (asked.vacancy) return { ...shown, aroundVacancy: asked.vacancy };
      if (asked.id && !this.shownIds.includes(asked.id)) return { ...shown, around: asked.id };
      return previous?.value ?? null;
    },
  });

  /** The rows of the page last answered; a plain copy, since the request follows the anchor that reads it. */
  private shownIds: readonly string[] = [];

  protected readonly read = this.api.applications(
    () => this.anchor() ?? { segment: this.segment(), q: this.q(), page: this.page() },
  );
  /** The page last answered, kept while the next one loads; `null` before the first answer and after a failure. */
  protected readonly found = linkedSignal<ApplicationPage | undefined, ApplicationPage | null>({
    source: () => (this.read.hasValue() ? this.read.value() : undefined),
    computation: (value, previous) =>
      value ?? (this.read.isLoading() ? (previous?.value ?? null) : null),
  });
  protected readonly loadError = computed(() => {
    const error = this.read.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  private readonly settings = this.api.settings();
  /** Today in the zone of the pipeline; the zone of a server without settings until they are read. */
  protected readonly today = computed(() => {
    const zone = this.settings.hasValue() ? this.settings.value().schedule.zone : DEFAULT_ZONE;
    return isoDay(new Date(), zone);
  });

  /** Under 900px the pane opens under the current row. */
  protected readonly phone = phoneWidth();
  /** The list and the settings answered: the page shows its blocks together, so nothing moves after. */
  protected readonly ready = computed(
    () => (this.found() !== null || this.loadError() !== null) && !this.settings.isLoading(),
  );
  protected readonly nothingApplied = computed(() => this.found()?.counts.all === 0);
  protected readonly segments = computed<Segment[]>(() => {
    const found = this.found();
    const w = this.t().applied;
    const hints = found ? segmentHints(w, this.i18n.formats(), found) : {};
    return SEGMENTS.map((id) => ({
      id,
      label: w.page.segments[id],
      count: found?.counts[id] ?? null,
      hint: id === 'open' || id === 'closed' ? hints[id] : undefined,
    }));
  });
  protected readonly empty = computed(() =>
    emptyText(this.t().applied, this.segment(), this.q() || null),
  );

  protected readonly columns = computed<readonly Column[]>(() => {
    const c = this.t().applied.page.columns;
    return [
      { key: 'application', header: c.application },
      {
        key: 'applied',
        header: c.applied,
        muted: true,
        nowrap: true,
        wide: true,
        besidePane: true,
      },
      { key: 'status', header: c.status },
      { key: 'last', header: c.last, wide: true },
    ];
  });

  private readonly items = computed(() => this.found()?.items ?? []);
  private readonly ids = computed(() => this.items().map((item) => item.id));
  protected readonly current = computed(() => currentOf(this.ids(), this.id() ?? null));
  protected readonly selected = computed<Application | null>(
    () => this.items().find((item) => item.id === this.current()) ?? null,
  );
  protected readonly selectedLogo = computed(() =>
    this.logos.logo(this.selected()?.companyId ?? null),
  );
  protected readonly rows = computed<TableRow<AppliedRow>[]>(() => {
    const today = this.today();
    const w = this.t().applied;
    const f = this.i18n.formats();
    return this.items().map((item) => {
      const last = lastActivity({ w, f }, item, today);
      return {
        key: item.id,
        data: {
          role: item.role,
          company: item.company,
          logo: this.logos.logo(item.companyId),
          applied: when(w, f, item.appliedAt, today),
          status: rowStatusPill(w, item.status),
          reminder: reminderPill(w, item),
          what: last.what,
          when: last.when,
        },
      };
    });
  });
  /** A form is open in the pane: Esc closes it. */
  protected readonly formShown = signal(false);
  /** The keys that do something now. */
  protected readonly keys = computed<readonly KeyHint[]>(() => {
    const w = this.t().applied.page.keys;
    const hints: KeyHint[] = [];
    if (this.rows().length > 1) hints.push({ keys: ['j', 'k'], label: w.move });
    if (this.formShown()) return [...hints, { keys: ['Esc'], label: w.closeForm }];
    if (this.selected()?.vacancyId) hints.push({ keys: ['o'], label: w.open });
    return hints;
  });
  protected readonly registering = signal(false);
  /** The line above the table after a registration; `null` for none. */
  protected readonly registered = signal<string | null>(null);

  constructor() {
    effect(() => {
      this.shownIds = this.ids();
    });
    effect((onCleanup) => {
      const text = this.search();
      const timer = setTimeout(() => this.searchFor(text), SEARCH_DEBOUNCE_MS);
      onCleanup(() => clearTimeout(timer));
    });
    // The answer of such a request sets the segment, the search and the page the toolbar and the pager show.
    effect(() => {
      const found = this.read.hasValue() ? this.read.value() : null;
      if (!found || !this.anchor()) return;
      untracked(() => {
        this.segment.set(found.segment);
        this.q.set(found.q ?? '');
        this.search.set(found.q ?? '');
        this.page.set(found.page);
        if (this.vacancy()) this.goTo({ id: found.selected, vacancy: null });
      });
    });
  }

  protected chooseSegment(id: string): void {
    this.registered.set(null);
    this.leaveAnchor();
    this.segment.set(id as ApplicationSegment);
    this.page.set(0);
  }

  protected turnPage(page: number): void {
    this.registered.set(null);
    this.leaveAnchor();
    this.page.set(page);
  }

  /** Makes a row current; the history keeps no entry per row. */
  protected select(id: string): void {
    this.goTo({ id });
  }

  /** The selected application changed on the server: the page that holds it is read again. */
  protected readAgain(): void {
    const id = this.current();
    if (id === null) return;
    this.anchor.set({ segment: this.segment(), q: this.q(), around: id });
    if (this.id() !== id) this.goTo({ id });
  }

  protected register(): void {
    this.registering.set(true);
  }

  protected onRegistered(application: Application): void {
    this.registering.set(false);
    this.registered.set(
      this.t().applied.page.registeredText(application.company, application.role),
    );
    this.show(application.id);
  }

  protected showStored(application: Application): void {
    this.registering.set(false);
    this.registered.set(null);
    this.show(application.id);
  }

  protected openVacancy(): void {
    const vacancyId = this.selected()?.vacancyId;
    if (vacancyId) void this.router.navigate(['/vacancy', vacancyId]);
  }

  protected goToPrepare(): void {
    void this.router.navigate(['/prepare']);
  }

  protected tryAgain(): void {
    this.read.reload();
  }

  protected onKey(event: KeyboardEvent): void {
    if (ignoredKey(event) || this.current() === null) return;
    if (event.key === 'j' || event.key === 'k') {
      event.preventDefault();
      this.move(event.key === 'j' ? 1 : -1);
    } else if (event.key === 'o' && this.selected()?.vacancyId) {
      event.preventDefault();
      this.openVacancy();
    }
  }

  /** Shows an application that may be on another page: the page that holds it is asked for. */
  private show(id: string): void {
    this.anchor.set({ segment: this.segment(), q: this.q(), around: id });
    this.goTo({ id });
  }

  private searchFor(text: string): void {
    if (text === this.q()) return;
    this.registered.set(null);
    this.leaveAnchor();
    this.q.set(text);
    this.page.set(0);
  }

  /** The user moved on: the list is read by page again, from its first row. */
  private leaveAnchor(): void {
    this.anchor.set(null);
    if (this.id()) this.goTo({ id: null });
  }

  private goTo(query: Record<string, string | null>): void {
    void this.router.navigate(['/applied'], {
      queryParams: query,
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  /** Moves to the next or previous row of the page; stays at the ends. */
  private move(step: 1 | -1): void {
    const ids = this.ids();
    const at = ids.indexOf(this.current() ?? '') + step;
    if (at < 0 || at >= ids.length) return;
    this.select(ids[at]);
    queueMicrotask(() =>
      this.host.nativeElement
        .querySelectorAll<HTMLElement>('app-data-table tbody tr[data-key]')
        [at]?.focus({ preventScroll: true }),
    );
  }
}
