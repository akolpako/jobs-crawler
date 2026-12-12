import { Component, computed, inject } from '@angular/core';
import { OnboardingNotice } from '../onboarding/onboarding-notice';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { Run } from '../api/run';
import { SourceConfig } from '../api/source';
import { timeWords } from '../collect/cooldown-words';
import { runResult, runStatus } from '../collect/launches';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Bar, BarList } from '../shared/bar-list/bar-list';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Pipeline } from '../shell/pipeline/pipeline';
import { Sheet } from '../shared/sheet/sheet';
import { StatusIcon, StatusKind } from '../shared/status-icon/status-icon';
import { Usage } from '../shared/usage/usage';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { AttentionList } from './attention/attention';
import { Funnel } from './funnel/funnel';
import { attentionItems } from './attention-view';
import type { Catalog } from '../i18n/en';
import { Formats, I18n } from '../i18n/i18n';
import { reasonLabel } from '../shared/mark-words';

/** The zone of the pipeline on a server without settings, as there. */
const DEFAULT_ZONE = 'UTC';

/** The ISO day `days` before `now` in `zone`, the zone of the pipeline (`schedule.zone` of the settings). */
export function isoDay(now: Date, zone: string, days = 0): string {
  const format = new Intl.DateTimeFormat('en-CA', { timeZone: zone });
  return format.format(new Date(now.getTime() - days * 86_400_000));
}

interface SourceToday {
  readonly name: string;
  readonly status: StatusKind;
  /** The word of the icon where the status's own would not say it, such as `Blocked`. */
  readonly label: string | undefined;
  /** How the last run stopped and when the source may run again; `null` for a healthy source. */
  readonly note: string | null;
  readonly found: number | string;
  readonly fresh: number | string;
  readonly used: number;
  readonly limit: number;
}

/**
 * The start page: the pipeline large, what needs the user, the funnel of all time, why the user rejects and the
 * sources today; the line under the title says when the last collection started. Nothing here changes data but the
 * play buttons and a button that starts the evaluation again.
 */
@Component({
  selector: 'app-digest-page',
  imports: [
    Sheet,
    Pipeline,
    AttentionList,
    BarList,
    DataTable,
    CellTemplate,
    Funnel,
    StatusIcon,
    Usage,
    LoadProblem,
  ],
  templateUrl: './digest-page.html',
  styleUrl: './digest-page.css',
  host: { class: 'screen no-side' },
})
export class DigestPage {
  private readonly api = inject(JobsApi);
  protected readonly pipeline = inject(PipelineStore);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly notice = inject(OnboardingNotice);

  private readonly now = new Date();
  private readonly settings = this.api.settings();
  /** Days of the stats are the server's: the stats wait for the settings, or their failure, to know the zone. */
  private readonly zone = computed(() => {
    if (this.settings.hasValue()) return this.settings.value().schedule.zone;
    return this.settings.error() ? DEFAULT_ZONE : undefined;
  });
  protected readonly month = this.api.stats(() => this.statsPeriod(29));
  private readonly sources = this.api.sources();
  private readonly launches = this.api.launches(() => 0);

  /** When the last collection started; nothing before the first one. */
  protected readonly subtitle = computed(() => {
    const at = this.pipeline.value()?.collect.lastRunAt;
    return at ? this.t().digest.lastCollected(this.i18n.formats().moment(at, this.now)) : null;
  });

  /**
   * The reads that set the heights of the blocks have answered, or failed: until then the page shows only its title,
   * so nothing on it moves when they come.
   */
  protected readonly ready = computed(
    () =>
      !this.pipeline.loading() &&
      [this.settings, this.month, this.sources, this.launches].every(answered),
  );

  /** A box shows only what its read answered: one that failed would claim an empty state it does not know. */
  protected readonly shown = computed(() => ({
    pipeline: this.pipeline.value() !== null,
    reasons: this.month.hasValue(),
    sources: this.sources.hasValue() && this.launches.hasValue(),
  }));

  protected readonly funnel = computed(() => this.pipeline.value()?.funnel ?? []);

  protected readonly reasons = computed<Bar[]>(() => {
    if (!this.month.hasValue()) return [];
    return this.month.value().rejectReasons.map((reason) => ({
      label: reasonLabel(this.t().shared.marks, reason),
      value: reason.count,
    }));
  });

  protected readonly attention = computed(() =>
    attentionItems(this.t(), this.pipeline.value() ?? undefined),
  );

  protected readonly sourceColumns = computed<readonly Column[]>(() => {
    const c = this.t().digest.columns;
    return [
      { key: 'name', header: c.name },
      { key: 'found', header: c.found, num: true },
      { key: 'fresh', header: c.fresh, num: true },
      { key: 'usage', header: c.usage },
    ];
  });

  protected readonly sourceRows = computed<TableRow<SourceToday>[]>(() => {
    const launches = this.launches.hasValue() ? this.launches.value().items : [];
    const runs = launches.flatMap((launch) => launch.runs);
    return this.sources
      .value()
      .filter((source) => source.enabled && source.adapter)
      .map((source) => ({
        key: source.id,
        data: sourceToday(
          { t: this.t(), f: this.i18n.formats() },
          source,
          runs.find((run) => run.source === source.id),
          this.now,
        ),
      }));
  });

  private statsPeriod(daysBefore: number): { from: string; to: string } | undefined {
    const zone = this.zone();
    if (zone === undefined) return undefined;
    return { from: isoDay(this.now, zone, daysBefore), to: isoDay(this.now, zone) };
  }

  /** The first read that failed, in one sentence; the settings fall back to the zone of a server without them. */
  protected readonly error = computed(() => {
    const error =
      this.pipeline.failure() ??
      this.month.error() ??
      this.sources.error() ??
      this.launches.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  /** Reads again what failed. */
  protected retry(): void {
    if (this.pipeline.failure()) this.pipeline.reload();
    for (const read of [this.month, this.sources, this.launches]) {
      if (read.error()) read.reload();
    }
  }
}

/** A read that has its value or has failed. */
function answered(read: { hasValue(): boolean; status(): string }): boolean {
  return read.hasValue() || read.status() === 'error';
}

/** A source with its last run: a healthy one says nothing but its numbers, a zero is an empty cell. */
function sourceToday(
  { t, f }: { t: Catalog; f: Formats },
  source: SourceConfig,
  last: Run | undefined,
  now: Date,
): SourceToday {
  const usage = {
    name: source.badge?.name ?? source.id,
    used: source.requestsToday,
    limit: source.limits.requestsPerDay,
  };
  if (!last) {
    return { ...usage, status: 'idle', label: undefined, note: null, found: '', fresh: '' };
  }
  const status = runStatus(last);
  const quiet = status === 'ok' || status === 'run';
  const blocked = last.marks.includes('blocked');
  const result = blocked ? t.digest.blocked : runResult(t.collect, last);
  return {
    ...usage,
    status,
    label: blocked ? t.digest.marks.blocked : undefined,
    note: quiet ? null : t.digest.sourceNote(result, nextRun(t, f, source, now)),
    found: last.counters.found || '',
    fresh: last.counters.new || '',
  };
}

/** When a held source may run again; `null` when it may run now. */
function nextRun(t: Catalog, f: Formats, source: SourceConfig, now: Date): string | null {
  const at = source.nextRunAt;
  if (at === null || Date.parse(at) <= now.getTime()) return null;
  const date = new Date(at);
  const words = timeWords(f, date, now);
  return date.toDateString() === now.toDateString() ? t.digest.after(words) : words;
}
