import { Component, computed, inject } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { Run } from '../api/run';
import { SourceConfig } from '../api/source';
import { blockedWords, timeWords } from '../collect/cooldown-words';
import { runResult, runStatus } from '../collect/launches';
import { scheduleWords } from '../collect/schedule-words';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Bar, BarList } from '../shared/bar-list/bar-list';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Pipeline } from '../shell/pipeline/pipeline';
import { Sheet } from '../shared/sheet/sheet';
import { StatusIcon, StatusKind } from '../shared/status-icon/status-icon';
import { Usage } from '../shared/usage/usage';
import { AttentionList } from './attention/attention';
import { attentionItems } from './attention-view';

/** The zone of the pipeline on a server without settings, as there. */
const DEFAULT_ZONE = 'Europe/Zurich';
const LONG_DAY = new Intl.DateTimeFormat('en-GB', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
});
const AT = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });

/** The ISO day `days` before `now` in `zone`, the zone of the pipeline (`schedule.zone` of the settings). */
export function isoDay(now: Date, zone: string, days = 0): string {
  const format = new Intl.DateTimeFormat('en-CA', { timeZone: zone });
  return format.format(new Date(now.getTime() - days * 86_400_000));
}

interface SourceToday {
  readonly name: string;
  readonly status: StatusKind;
  readonly result: string;
  readonly found: number | string;
  readonly fresh: number | string;
  readonly used: number;
  readonly limit: number;
  readonly next: string;
}

/**
 * The start page: the pipeline large, what needs attention, the funnel of the week, why the user rejects and the
 * sources today; the open vacancies in total are in the line under the title. Nothing here changes data but the play button of Collect.
 */
@Component({
  selector: 'app-digest-page',
  imports: [Sheet, Pipeline, AttentionList, BarList, DataTable, CellTemplate, StatusIcon, Usage],
  templateUrl: './digest-page.html',
  styleUrl: './digest-page.css',
  host: { class: 'screen no-side' },
})
export class DigestPage {
  private readonly api = inject(JobsApi);
  protected readonly pipeline = inject(PipelineStore);

  private readonly now = new Date();
  private readonly settings = this.api.settings();
  /** Days of the stats are the server's: the stats wait for the settings, or their failure, to know the zone. */
  private readonly zone = computed(() => {
    if (this.settings.hasValue()) return this.settings.value().schedule.zone;
    return this.settings.error() ? DEFAULT_ZONE : undefined;
  });
  protected readonly week = this.api.stats(() => this.statsPeriod(6));
  protected readonly month = this.api.stats(() => this.statsPeriod(29));
  private readonly sources = this.api.sources();
  private readonly launches = this.api.launches(() => 0);

  protected readonly subtitle = computed(() => {
    const pipeline = this.pipeline.value();
    const day = LONG_DAY.format(this.now);
    const parts = [pipeline ? `${day} · ${openWords(pipeline.openVacancies)}.` : `${day}.`];
    const last = pipeline?.collect.lastRunAt;
    if (last) parts.push(`Last collection ${AT.format(new Date(last))}.`);
    if (this.settings.hasValue()) {
      const words = scheduleWords(this.settings.value().schedule, this.now);
      parts.push(words.next ? `Next one ${words.next}.` : 'No collection is scheduled.');
    }
    return parts.join(' ');
  });

  protected readonly funnel = computed<Bar[]>(() => {
    if (!this.week.hasValue()) return [];
    const funnel = this.week.value().funnel;
    return [
      { label: 'Found', value: funnel.found },
      { label: 'Passed the title rules', value: funnel.passedTitle },
      { label: 'With text', value: funnel.fetched },
      { label: 'Passed the filters', value: funnel.passedFilters },
      { label: 'Shortlisted', value: funnel.shortlisted },
      { label: 'Applied', value: funnel.applied },
    ];
  });

  protected readonly reasons = computed<Bar[]>(() => {
    if (!this.month.hasValue()) return [];
    return this.month
      .value()
      .rejectReasons.map((reason) => ({ label: reason.label, value: reason.count }));
  });

  protected readonly attention = computed(() =>
    attentionItems(this.pipeline.value()?.attention ?? []),
  );

  protected readonly sourceColumns: readonly Column[] = [
    { key: 'name', header: 'Source' },
    { key: 'result', header: 'Last run', muted: true },
    { key: 'found', header: 'Found', num: true },
    { key: 'fresh', header: 'New', num: true },
    { key: 'usage', header: 'Requests today' },
    { key: 'next', header: 'Next run allowed', muted: true },
  ];

  protected readonly sourceRows = computed<TableRow<SourceToday>[]>(() => {
    const launches = this.launches.hasValue() ? this.launches.value().items : [];
    const runs = launches.flatMap((launch) => launch.runs);
    return this.sources
      .value()
      .filter((source) => source.enabled && source.adapter)
      .map((source) => ({
        key: source.id,
        data: sourceToday(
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

  protected readonly error = computed(() => {
    const error = this.week.error() ?? this.month.error();
    return error ? problemMessage(error) : null;
  });
}

function openWords(count: number): string {
  return `${count} open ${count === 1 ? 'vacancy' : 'vacancies'}`;
}

/** A source with its last run; without one, dashes. */
function sourceToday(source: SourceConfig, last: Run | undefined, now: Date): SourceToday {
  const usage = {
    name: source.badge?.name ?? source.id,
    used: source.requestsToday,
    limit: source.limits.requestsPerDay,
    next: [nextRun(source.nextRunAt, now), blockedWords(source)].filter(Boolean).join(', '),
  };
  if (!last) return { ...usage, status: 'idle', result: 'no run yet', found: '—', fresh: '—' };
  return {
    ...usage,
    status: runStatus(last),
    result: runResult(last),
    found: last.counters.found,
    fresh: last.counters.new,
  };
}

function nextRun(at: string | null, now: Date): string {
  if (at === null || Date.parse(at) <= now.getTime()) return 'any time';
  const date = new Date(at);
  const words = timeWords(date, now);
  return date.toDateString() === now.toDateString() ? `after ${words}` : words;
}
