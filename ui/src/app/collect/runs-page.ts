import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  effect,
  inject,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { form, FormField, submit } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { isSkipped, Run } from '../api/run';
import { I18n } from '../i18n/i18n';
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
const TRIGGER_BY: Readonly<Record<string, string>> = {
  schedule: 'the schedule',
  manual: 'Collect now',
  startup: 'the server after a day without a run',
  agent: 'the agent',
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
  private readonly t = inject(I18n).t;
  private readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);

  protected readonly page = signal(0);
  protected readonly launches = this.api.launches(this.page);
  protected readonly sources = this.api.sources();

  protected readonly collect = signal({ source: '', dryRun: false });
  protected readonly collectForm = form(this.collect);
  protected readonly collectMessage = signal<CollectMessage | null>(null);

  protected readonly loadError = computed(() => {
    const error = this.launches.error();
    return error ? problemMessage(error) : null;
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
  protected readonly days = computed(() => launchDays(this.items(), this.names(), new Date()));

  /** The first start until the user picks one; kept while it is on the page. */
  protected readonly current = linkedSignal<readonly { launchId: string }[], string | null>({
    source: this.items,
    computation: (items, previous) =>
      previous?.value && items.some((item) => item.launchId === previous.value)
        ? previous.value
        : (items[0]?.launchId ?? null),
  });

  protected readonly detail = computed(() => {
    const launch = this.items().find((item) => item.launchId === this.current());
    if (!launch) return null;
    const names = this.names();
    const row = launchRow(launch, names);
    const started = new Date(launch.startedAt);
    return {
      launch,
      title: `${dayLabel(started, new Date())} ${row.title.split(',')[0]}`,
      startedBy: TRIGGER_BY[launch.trigger] ?? launch.trigger,
      status: row.statusText,
      tone: PILL[row.status],
      facts: [
        {
          label: 'Duration',
          value: launch.finishedAt ? duration(launch.startedAt, launch.finishedAt) : 'running',
        },
        {
          label: launch.dryRun ? 'Would be new' : 'New vacancies',
          value: sum(launch.runs, (run) => run.counters.new),
        },
        { label: 'Requests', value: sum(launch.runs, (run) => run.counters.requests) },
      ],
      sources: sourceRows(launch, names).map((data): TableRow<SourceRow> => ({
        key: data.id,
        data,
      })),
      marks: launchMarks(this.t().shared.runMarks, launch),
      errors: launchErrors(launch, names),
    };
  });

  protected readonly sourceColumns: readonly Column[] = [
    { key: 'source', header: 'Source' },
    { key: 'found', header: 'Found', num: true },
    { key: 'fresh', header: 'New', num: true },
    { key: 'titleRejected', header: 'By title', num: true },
    { key: 'fetched', header: 'Texts', num: true },
    { key: 'closed', header: 'Taken down', num: true },
    { key: 'requests', header: 'Requests', num: true },
  ];

  private readonly running = computed(() =>
    this.items().some((launch) => launch.status === 'running'),
  );

  constructor() {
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

  protected start(event: Event): void {
    event.preventDefault();
    submit(this.collectForm, async () => {
      const { source, dryRun } = this.collect();
      const ask = { source: source || null, dryRun };
      this.collectMessage.set(null);
      if (!(await this.confirmation.ask(await collectQuestionNow(this.api, ask)))) return;
      try {
        const started = await this.api.startCollection(ask);
        const runs = await Promise.all(started.runIds.map((id) => this.api.run(id)));
        this.collectMessage.set(collectMessage(runs, this.t().shared.runMarks.hints.budget));
      } catch (error) {
        const text =
          error instanceof HttpErrorResponse && error.status === 409 && error.error?.runIds
            ? 'A collection is already running. Wait until it finishes.'
            : problemMessage(error);
        this.collectMessage.set({ kind: 'error', text, skipped: [] });
      }
      this.page.set(0);
      this.current.set(null);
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
function collectMessage(runs: readonly Run[], budgetHint: string): CollectMessage {
  const skipped = runs.filter(isSkipped).map((run) => ({
    source: run.source ?? '—',
    reason: run.errors[0] ?? skipReason(run, budgetHint),
  }));
  const started = runs.length - skipped.length;
  const startedText = started === 1 ? '1 run' : `${started} runs`;
  const text =
    skipped.length === 0
      ? `Collection started: ${startedText}.`
      : `Collection started: ${startedText}, skipped: ${skipped.length}.`;
  return { kind: started > 0 ? 'ok' : 'warn', text, skipped };
}

function skipReason(run: Run, budgetHint: string): string {
  return run.marks.includes('budget') ? budgetHint : 'There was nothing to request.';
}
