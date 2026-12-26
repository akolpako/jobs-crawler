import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { form, FormField, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { pageOf, pageWithin } from './raw-page';
import { JobsApi } from '../api/jobs-api';
import { SourceConfig } from '../api/source';
import { VacancyPage } from '../api/vacancy';
import { failedReads, Read, readList } from '../api/failed-reads';
import { I18n } from '../i18n/i18n';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { cardCheckFacts } from './card-check';
import { CollectMessage, collectMessage, SkippedStart } from './collect-message';
import { CollectAsk, collectQuestion, collectRequest } from './collect-question';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { EmptyState } from '../shared/empty-state/empty-state';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { Pager } from '../shared/pager/pager';
import { Pill, PillTone } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';
import { StatusIcon } from '../shared/status-icon/status-icon';
import { Tip } from '../shared/tip/tip';
import { Who } from '../shared/who/who';
import { AttentionList } from '../digest/attention/attention';
import { focusWhenRendered } from '../shared/focus';
import { shownOnce } from '../shared/shown-once';
import { injectNextChange } from '../shared/next-change';
import { WriteControl } from '../shared/writes';
import { phoneWidth } from '../evaluate/phone';
import { CompanyLogos } from '../api/company-logos';
import {
  dayLabel,
  latestEnd,
  launchDays,
  launchProblems,
  launchRow,
  SourceNames,
  SourceRow,
  sourceRows,
  sum,
} from './launches';
import { rawStatus } from './raw-page';
import { RunRequestsDialog } from './run-requests/run-requests-dialog';
import { SideReads } from './side-reads';
import { RunList } from '../shared/run-list/run-list';
import { Kv } from '../shared/kv/kv';

/** How often the runs are read again while one is in progress. */
export const RUNNING_POLL_MS = 2000;

/** How many of the new vacancies of a start its pane shows; the rest are one link away. */
const NEW_SHOWN = 3;

/**
 * Every start of the collector with its runs by source, and starting one by hand, for one source or dry, once the user
 * agreed to the requests it sends.
 */
@Component({
  selector: 'app-runs-page',
  imports: [
    FormField,
    RouterLink,
    NgTemplateOutlet,
    Sheet,
    RunList,
    Pager,
    Pill,
    DataTable,
    CellTemplate,
    StatusIcon,
    EmptyState,
    LoadProblem,
    StageProblems,
    AttentionList,
    WriteControl,
    Tip,
    Who,
    RunRequestsDialog,
    Kv,
  ],
  templateUrl: './runs-page.html',
  styleUrl: './runs-page.css',
})
export class RunsPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly nextChange = injectNextChange();
  protected readonly logos = inject(CompanyLogos);
  protected readonly phone = phoneWidth();

  /** The page from the query (`?page=`), counted from 1; the first when absent. */
  readonly page = input<string>();
  /** The start from the query (`?launch=`); the first on the page when absent or not on it. */
  readonly launch = input<string>();
  /** The run whose requests are open, from the query (`?requests=`). */
  readonly requests = input<string>();

  protected readonly pageIndex = linkedSignal(() => pageOf(this.page()));
  protected readonly launches = this.api.launches(this.pageIndex);
  protected readonly sources = this.api.sources();
  protected readonly sourceList = computed(() => readList(this.sources));
  private readonly side = inject(SideReads, { optional: true });

  /** The sources a start can name; the server would also collect a disabled one. */
  protected readonly startable = computed(() => this.sourceList().filter(canStart));

  /** What the form asks for; a picked source that stops being offered falls back to all enabled ones. */
  protected readonly collect = linkedSignal<readonly SourceConfig[], CollectChoice>({
    source: () => this.startable(),
    computation: (offered, previous) => {
      const choice = previous?.value ?? { source: '', dryRun: false };
      return offered.some((s) => s.id === choice.source) ? choice : { ...choice, source: '' };
    },
  });
  protected readonly collectForm = form(this.collect);
  protected readonly collectMessage = signal<CollectMessage | null>(null);

  /** The id of the collection that runs now, the schedule's too; `null` for none. */
  private readonly runningId = computed(() => this.pipeline.value()?.collect.launchId ?? null);
  protected readonly running = computed(() => this.runningId() !== null);
  protected readonly stopping = computed(
    () => this.running() && (this.pipeline.value()?.collect.stopping ?? false),
  );
  /** The button of the form takes no press: its request runs, or the stop is already asked for. */
  protected readonly startBusy = computed(() => {
    const busy = this.pipeline.busyActs();
    if (this.running()) return this.stopping() || busy.includes('stop-collect');
    return this.collectForm().submitting() || busy.includes('collect');
  });

  /** The page of the address lies past the last one: the answer is empty and its range would be wrong. */
  protected readonly pastTheEnd = computed(() => {
    if (!this.launches.hasValue()) return false;
    const result = this.launches.value();
    return pageWithin(this.pageIndex(), result.size, result.total) !== this.pageIndex();
  });

  private readonly names = computed<SourceNames>(() => {
    const byId = new Map(
      this.sourceList().map((source) => [source.id, source.badge?.name ?? source.id]),
    );
    return (source) => (source === null ? '—' : (byId.get(source) ?? source));
  });

  private readonly items = computed(() =>
    this.launches.hasValue() ? this.launches.value().items : [],
  );
  private readonly words = computed(() => ({
    w: this.t().collect,
    f: this.i18n.formats(),
    providers: this.t().settings.ai.providers,
  }));
  protected readonly days = computed(() =>
    launchDays(this.words(), this.items(), this.names(), new Date()),
  );

  /** The start shown: the one picked while it is on the page, else the first. */
  protected readonly current = computed(() => this.picked() ?? this.items()[0]?.launchId ?? null);

  /**
   * The start the user or the address picked, kept while it is on the page; `null` follows the first, so a list that
   * arrives after Collect now shows its new start rather than the first of the old list.
   */
  private readonly picked = linkedSignal<
    { items: readonly { launchId: string }[]; asked: string | undefined },
    string | null
  >({
    source: () => ({ items: this.items(), asked: this.launch() }),
    computation: ({ items, asked }, previous) => {
      const on = (id: string | null | undefined) => !!id && items.some((i) => i.launchId === id);
      if (on(asked) && asked !== previous?.source.asked) return asked ?? null;
      if (on(previous?.value)) return previous?.value ?? null;
      if (on(asked)) return asked ?? null;
      return null;
    },
  });

  protected readonly detail = computed(() => {
    const launch = this.items().find((item) => item.launchId === this.current());
    if (!launch) return null;
    const names = this.names();
    const words = this.words();
    const now = new Date();
    const row = launchRow(words, launch, names, now);
    const fresh = sum(launch.runs, (run) => run.counters.new);
    // A run that goes is listed before its first request: its name opens what it waits for.
    const listed = launch.runs.some(
      (run) => run.status === 'running' || run.counters.found > 0 || run.counters.requests > 0,
    );
    const sources = listed ? sourceRows(words.w, launch, names) : [];
    return {
      launch,
      title: `${dayLabel(words, new Date(launch.startedAt), now)} ${row.title.split(',')[0]}`,
      problems: launchProblems(words, launch, names, now, this.sourceList()),
      cardChecks: cardCheckFacts(words, launch.runs, names),
      sources,
      table: sources.map((data): TableRow<SourceRow> => ({ key: data.id, data })),
      fresh: launch.dryRun ? 0 : fresh,
    };
  });

  /** The run whose requests are shown in a window; `null` for none. */
  protected readonly requestsOf = linkedSignal(() => this.requests() || null);
  /** What the list knows of that run; `null` for a run that is not on the page. */
  protected readonly requestsRun = computed(() => {
    const id = this.requestsOf();
    const run = this.items()
      .flatMap((launch) => launch.runs)
      .find((each) => each.id === id);
    return run ? { source: this.names()(run.source), sent: run.counters.requests } : null;
  });

  /** The new vacancies of the start shown, its first few; nothing is read for a dry run or one that found none. */
  private readonly freshOfLaunch = this.api.vacancies(() => {
    const detail = this.detail();
    if (!detail || detail.fresh === 0) return undefined;
    return { status: [], launchId: detail.launch.launchId, source: '', q: '', page: 0 };
  });

  /**
   * The new vacancies and the failure last answered for the start shown. A poll reads them again, and both stay until
   * its answer: the block of the pane and the load problem keep their places.
   */
  private readonly freshRead = linkedSignal<FreshAnswer, FreshKept>({
    source: () => ({
      launchId: this.detail()?.launch.launchId,
      found: this.freshOfLaunch.hasValue() ? this.freshOfLaunch.value() : undefined,
      error: this.freshOfLaunch.error(),
      loading: this.freshOfLaunch.isLoading(),
    }),
    computation: ({ launchId, found, error, loading }, previous) => {
      const kept = previous?.value.launchId === launchId ? previous?.value : undefined;
      return {
        launchId,
        found: found ?? kept?.found,
        error: error ?? (loading ? kept?.error : undefined),
      };
    },
  });
  private readonly freshProblem: Read = {
    error: computed(() => this.freshRead().error),
    reload: () => this.freshOfLaunch.reload(),
  };

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.launches, this.sources, this.freshProblem, ...(this.side?.sideReads ?? [])],
  );

  protected readonly freshRows = computed<TableRow<FreshRow>[]>(() => {
    const detail = this.detail();
    const found = this.freshRead().found;
    if (!detail || detail.fresh === 0 || !found) return [];
    return found.items.slice(0, NEW_SHOWN).map((vacancy) => {
      const status = rawStatus(this.t(), vacancy);
      return {
        key: vacancy.id,
        data: {
          role: vacancy.role,
          company: vacancy.company,
          logo: this.logos.logo(vacancy.companyId),
          status: status.text,
          tone: status.tone,
          hint: status.hint ?? null,
        },
      };
    });
  });

  protected readonly freshColumns = computed<readonly Column[]>(() => {
    const c = this.t().collect.raw.columns;
    return [
      { key: 'vacancy', header: c.vacancy },
      { key: 'status', header: c.status },
    ];
  });

  protected readonly sourceColumns = computed<readonly Column[]>(() => {
    const w = this.t().collect.runs;
    const c = w.columns;
    const dry = this.detail()?.launch.dryRun ?? false;
    return [
      { key: 'source', header: c.source },
      { key: 'found', header: c.found, num: true },
      { key: 'fresh', header: c.fresh, num: true, hint: dry ? w.hints.wouldBeNew : undefined },
      { key: 'titleRejected', header: c.titleRejected, num: true, hint: w.hints.titleRejected },
      { key: 'merged', header: c.merged, num: true, hint: w.hints.merged },
      { key: 'fetched', header: c.fetched, num: true, hint: w.hints.fetched },
      { key: 'requests', header: c.requests, num: true },
    ];
  });

  /** A source on a phone: its numbers with their words, the empty ones left out. */
  protected numbers(row: SourceRow): { label: string; value: number }[] {
    const w = this.t().collect.runs.lineWords;
    const cells = [
      { label: w.found, value: row.found },
      { label: w.fresh, value: row.fresh },
      { label: w.titleRejected, value: row.titleRejected },
      { label: w.merged, value: row.merged },
      { label: w.fetched, value: row.fetched },
      { label: w.requests, value: row.requests },
    ];
    return cells.filter((cell): cell is { label: string; value: number } => cell.value !== '');
  }

  /** The form, the list and the pane come together once the runs, the sources and the pipeline answer. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      (this.launches.hasValue() || this.launches.error() !== undefined) &&
      (this.sources.hasValue() || this.sources.error() !== undefined),
  );

  private readonly listsRunning = computed(() =>
    this.items().some((launch) => launch.status === 'running'),
  );

  constructor() {
    // A page past the end, from an old link or a list that has shrunk, turns into the last page that has rows.
    effect(() => {
      if (!this.pastTheEnd() || !this.launches.hasValue()) return;
      const result = this.launches.value();
      this.pageIndex.set(pageWithin(untracked(this.pageIndex), result.size, result.total));
    });
    // The address keeps the page and a start the user picked, so a reload and Back show the same one.
    effect(() => {
      const query = { page: this.pageIndex() > 0 ? String(this.pageIndex() + 1) : null };
      untracked(() => this.keep(query));
    });
    effect((onCleanup) => {
      if (!this.listsRunning() || this.launches.isLoading()) return; // poll again after every answer
      const timer = setTimeout(() => this.launches.reload(), RUNNING_POLL_MS);
      onCleanup(() => clearTimeout(timer));
    });
    // A run changes how many texts wait at its source, so the sources are read again once a newer one has ended.
    let lastEnd: number | undefined;
    effect(() => {
      if (!this.launches.hasValue()) return;
      const end = latestEnd(this.launches.value().items);
      untracked(() => {
        if (lastEnd !== undefined && end > lastEnd) this.sources.reload();
        lastEnd = Math.max(end, lastEnd ?? 0);
        this.side?.runEnded(end);
      });
    });
    // A start of the schedule or of another tab, and its end: the pipeline sees them, the list reads itself again.
    let shownId: string | null | undefined;
    effect(() => {
      if (!this.pipeline.value()) return;
      const id = this.runningId();
      untracked(() => {
        if (shownId !== undefined && id !== shownId) this.launches.reload();
        shownId = id;
      });
    });
    // A collection started from the strip shows up here at once.
    const seen = untracked(this.pipeline.started);
    effect(() => {
      if (this.pipeline.started() !== seen) this.launches.reload();
    });
  }

  protected pick(launchId: string): void {
    this.picked.set(launchId);
    this.keep({ launch: launchId });
  }

  /** The start is kept with the run, so a newer one does not take its place under the window. */
  protected openRequests(runId: string): void {
    const launch = this.current();
    this.picked.set(launch);
    this.requestsOf.set(runId);
    this.keep({ launch, requests: runId });
  }

  /** The focus returns to the name of the source, or to the current start when its pane does not show the run. */
  protected closeRequests(runId: string): void {
    this.requestsOf.set(null);
    this.keep({ requests: null });
    focusWhenRendered(
      this.injector,
      () =>
        this.host.querySelector<HTMLElement>(`[data-run="${CSS.escape(runId)}"]`) ??
        this.host.querySelector<HTMLElement>('app-run-list .is-current'),
    );
  }

  private keep(query: Record<string, string | null>): void {
    void this.router.navigate([], {
      queryParams: query,
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  protected start(event: Event): void {
    event.preventDefault();
    if (this.running()) {
      void this.pipeline.stopCollection(this.readLaunches);
      return;
    }
    submit(this.collectForm, () => {
      const { source, dryRun } = this.collect();
      return this.pipeline.write(
        'collect',
        () => {
          this.collectMessage.set(null);
          return this.askAndCollect({ source: source || null, dryRun });
        },
        this.readLaunches,
      );
    });
  }

  /** Starts a source its pause held back, alone and live or dry as the start that skipped it. */
  protected startAnyway(again: NonNullable<SkippedStart['again']>): void {
    void this.pipeline.write(
      'collect',
      () => this.askAndCollect({ ...again, force: true }),
      this.readLaunches,
    );
  }

  /** The message of the last start stays until the new one has its own: its button has the focus. */
  private async askAndCollect(ask: CollectAsk): Promise<boolean> {
    const words = { t: this.t(), f: this.i18n.formats() };
    // Read fresh: the budget and rest of a source change by the minute, and it may have been switched off.
    const sources = await this.api.readSources().catch(() => null);
    const gone = sources?.find((s) => s.id === ask.source && !canStart(s));
    if (gone) {
      const text = this.t().collect.runs.sourceOff(gone.badge?.name ?? gone.id);
      this.showMessage({ kind: 'warn', text, skipped: [] });
      this.sources.reload();
      return false;
    }
    const question = collectQuestion(words, sources, ask, new Date());
    if (!(await this.confirmation.ask(question))) return false;
    try {
      const started = await this.api.startCollection(collectRequest(ask, question));
      const runs = await Promise.all(started.runIds.map((id) => this.api.run(id)));
      this.showMessage(collectMessage(words, runs, this.names(), new Date()));
    } catch (error) {
      const text =
        error instanceof HttpErrorResponse && error.status === 409 && error.error?.runIds
          ? this.t().collect.runs.alreadyRunning
          : problemMessage(error, this.t().problem);
      // A refused "Start anyway" can be pressed again.
      this.showMessage({ kind: 'error', text, skipped: this.collectMessage()?.skipped ?? [] });
    }
    this.pageIndex.set(0);
    this.picked.set(null);
    this.keep({ launch: null }); // the new start is shown, not the one picked before
    this.pipeline.collected();
    return true;
  }

  /** The focus moves to the message when the button that had it goes with the old one. */
  private showMessage(message: CollectMessage): void {
    const box = () => this.host.querySelector<HTMLElement>('.start-result');
    const held = box()?.contains(document.activeElement) ?? false;
    this.collectMessage.set(message);
    if (!held) return;
    focusWhenRendered(this.injector, () =>
      box()?.contains(document.activeElement) ? null : box(),
    );
  }

  /** The buttons that start a collection here stay busy until the list shows the start. */
  protected readonly readLaunches = (): Promise<void> => {
    const shown = this.nextChange(() =>
      this.launches.hasValue() ? this.launches.value() : this.launches.error(),
    );
    this.launches.reload();
    return shown;
  };
}

/** What the start form holds; an empty source is every enabled one. */
interface CollectChoice {
  readonly source: string;
  readonly dryRun: boolean;
}

/** Whether a start may name the source: it is switched on and this server can collect it. */
function canStart(source: SourceConfig): boolean {
  return source.enabled && source.adapter;
}

/** A new vacancy of a start in its pane. */
interface FreshRow {
  readonly role: string;
  readonly company: string | null;
  readonly logo: string | null;
  readonly status: string;
  readonly tone: PillTone;
  readonly hint: string | null;
}

/** What the read of the new vacancies of a start says now. */
interface FreshAnswer {
  readonly launchId: string | undefined;
  readonly found: VacancyPage | undefined;
  readonly error: unknown;
  readonly loading: boolean;
}

/** What stays on screen of that read. */
type FreshKept = Omit<FreshAnswer, 'loading'>;
