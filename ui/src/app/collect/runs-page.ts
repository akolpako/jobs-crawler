import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { form, FormField, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { pageOf, pageWithin } from './raw-page';
import { JobsApi } from '../api/jobs-api';
import { isSkipped, Run } from '../api/run';
import { I18n } from '../i18n/i18n';
import type { Catalog } from '../i18n/en';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { collectQuestionNow } from './collect-question';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Kv } from '../shared/kv/kv';
import { Pager } from '../shared/pager/pager';
import { Pill, PillTone } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';
import { StatusIcon, StatusKind } from '../shared/status-icon/status-icon';
import {
  dayLabel,
  duration,
  launchDays,
  launchErrors,
  launchMarks,
  launchRow,
  SourceNames,
  SourceRow,
  sourceRows,
  sum,
} from './launches';
import { RunList } from '../shared/run-list/run-list';

/** How often the runs are read again while one is in progress. */
export const RUNNING_POLL_MS = 2000;

const PILL: Record<StatusKind, PillTone> = {
  ok: 'ok',
  warn: 'warn',
  fail: 'red',
  idle: 'neutral',
  run: 'violet',
};

/**
 * Every start of the collector with its runs by source, and starting one by hand, for one source or dry, once the user
 * agreed to the requests it sends.
 */
@Component({
  selector: 'app-runs-page',
  imports: [
    FormField,
    RouterLink,
    Sheet,
    RunList,
    Pager,
    Pill,
    Kv,
    DataTable,
    CellTemplate,
    StatusIcon,
    EmptyState,
  ],
  templateUrl: './runs-page.html',
  styleUrl: './runs-page.css',
})
export class RunsPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);
  private readonly router = inject(Router);

  /** The page from the query (`?page=`), counted from 1; the first when absent. */
  readonly page = input<string>();
  /** The start from the query (`?launch=`); the first on the page when absent or not on it. */
  readonly launch = input<string>();

  protected readonly pageIndex = linkedSignal(() => pageOf(this.page()));
  protected readonly launches = this.api.launches(this.pageIndex);
  protected readonly sources = this.api.sources();

  protected readonly collect = signal({ source: '', dryRun: false });
  protected readonly collectForm = form(this.collect);
  protected readonly collectMessage = signal<CollectMessage | null>(null);

  /** The page of the address lies past the last one: the answer is empty and its range would be wrong. */
  protected readonly pastTheEnd = computed(() => {
    if (!this.launches.hasValue()) return false;
    const result = this.launches.value();
    return pageWithin(this.pageIndex(), result.size, result.total) !== this.pageIndex();
  });

  protected readonly loadError = computed(() => {
    const error = this.launches.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  private readonly names = computed<SourceNames>(() => {
    const byId = new Map(
      this.sources.value().map((source) => [source.id, source.badge?.name ?? source.id]),
    );
    return (source) => (source === null ? '—' : (byId.get(source) ?? source));
  });

  private readonly items = computed(() =>
    this.launches.hasValue() ? this.launches.value().items : [],
  );
  private readonly words = computed(() => ({ w: this.t().collect, f: this.i18n.formats() }));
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
    const w = words.w;
    const row = launchRow(words, launch, names);
    const started = new Date(launch.startedAt);
    return {
      launch,
      title: `${dayLabel(words, started, new Date())} ${row.title.split(',')[0]}`,
      startedLine:
        w.runs.startedBy(w.startedBy[launch.trigger] ?? launch.trigger) +
        (launch.dryRun ? w.dryRunSuffix : ''),
      status: row.statusText,
      tone: PILL[row.status],
      facts: [
        {
          label: w.runs.duration,
          value: launch.finishedAt
            ? duration(w, launch.startedAt, launch.finishedAt)
            : w.result.running,
        },
        {
          label: launch.dryRun ? w.runs.wouldBeNew : w.runs.newVacancies,
          value: this.i18n.formats().number(sum(launch.runs, (run) => run.counters.new)),
        },
        {
          label: w.runs.requests,
          value: this.i18n.formats().number(sum(launch.runs, (run) => run.counters.requests)),
        },
      ],
      sources: sourceRows(w, launch, names).map((data): TableRow<SourceRow> => ({
        key: data.id,
        data,
      })),
      marks: launchMarks(this.t().shared.runMarks, launch),
      errors: launchErrors(launch, names),
    };
  });

  protected readonly sourceColumns = computed<readonly Column[]>(() => {
    const c = this.t().collect.runs.columns;
    return [
      { key: 'source', header: c.source },
      { key: 'found', header: c.found, num: true },
      { key: 'fresh', header: c.fresh, num: true },
      { key: 'titleRejected', header: c.titleRejected, num: true },
      { key: 'fetched', header: c.fetched, num: true },
      { key: 'closed', header: c.closed, num: true },
      { key: 'requests', header: c.requests, num: true },
    ];
  });

  private readonly running = computed(() =>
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
      if (!this.running() || this.launches.isLoading()) return; // poll again after every answer
      const timer = setTimeout(() => this.launches.reload(), RUNNING_POLL_MS);
      onCleanup(() => clearTimeout(timer));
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

  private keep(query: Record<string, string | null>): void {
    void this.router.navigate([], {
      queryParams: query,
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  protected start(event: Event): void {
    event.preventDefault();
    submit(this.collectForm, async () => {
      const { source, dryRun } = this.collect();
      const ask = { source: source || null, dryRun };
      this.collectMessage.set(null);
      const words = { t: this.t(), f: this.i18n.formats() };
      if (!(await this.confirmation.ask(await collectQuestionNow(words, this.api, ask)))) return;
      try {
        const started = await this.api.startCollection(ask);
        const runs = await Promise.all(started.runIds.map((id) => this.api.run(id)));
        this.collectMessage.set(collectMessage(this.t(), runs));
      } catch (error) {
        const text =
          error instanceof HttpErrorResponse && error.status === 409 && error.error?.runIds
            ? this.t().collect.runs.alreadyRunning
            : problemMessage(error, this.t().problem);
        this.collectMessage.set({ kind: 'error', text, skipped: [] });
      }
      this.pageIndex.set(0);
      this.picked.set(null);
      this.keep({ launch: null }); // the new start is shown, not the one picked before
      this.pipeline.refresh();
    });
  }
}

interface CollectMessage {
  readonly kind: 'ok' | 'warn' | 'error';
  readonly text: string;
  /** Runs that sent no request, with the reason. */
  readonly skipped: readonly { readonly source: string; readonly reason: string }[];
}

/** Says how many of the new runs started and why the others were skipped. */
function collectMessage(t: Catalog, runs: readonly Run[]): CollectMessage {
  const w = t.collect.runs;
  const skipped = runs.filter(isSkipped).map((run) => ({
    source: run.source ?? '—',
    reason: run.errors[0] ?? skipReason(t, run),
  }));
  const started = runs.length - skipped.length;
  const startedText = w.startedRuns(started);
  const text =
    skipped.length === 0 ? w.started(startedText) : w.startedSkipped(startedText, skipped.length);
  return { kind: started > 0 ? 'ok' : 'warn', text, skipped };
}

function skipReason(t: Catalog, run: Run): string {
  return run.marks.includes('budget')
    ? t.shared.runMarks.hints.budget
    : t.collect.runs.nothingToRequest;
}
