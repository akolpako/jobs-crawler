import { Component, computed, inject } from '@angular/core';
import { OnboardingNotice } from '../onboarding/onboarding-notice';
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
  protected readonly week = this.api.stats(() => this.statsPeriod(6));
  protected readonly month = this.api.stats(() => this.statsPeriod(29));
  private readonly sources = this.api.sources();
  private readonly launches = this.api.launches(() => 0);

  protected readonly subtitle = computed(() => {
    const pipeline = this.pipeline.value();
    const t = this.t();
    const f = this.i18n.formats();
    const day = f.longDay(this.now);
    const open = pipeline?.openVacancies;
    const parts = [
      open === undefined ? `${day}.` : `${day} · ${t.digest.open(f.number(open), open)}.`,
    ];
    if (this.settings.hasValue()) {
      const words = scheduleWords(t.collect.schedule, this.settings.value().schedule, this.now);
      parts.push(words.next ? t.digest.nextOne(words.next) : t.digest.noneScheduled);
    }
    return parts.join(' ');
  });

  /**
   * The reads that set the heights of the line under the title and of the blocks have answered, or failed: until
   * then the page shows only its title, so nothing on it moves when they come.
   */
  protected readonly ready = computed(
    () =>
      !this.pipeline.loading() &&
      answered(this.settings) &&
      answered(this.week) &&
      answered(this.month),
  );

  protected readonly funnel = computed<Bar[]>(() => {
    if (!this.week.hasValue()) return [];
    const funnel = this.week.value().funnel;
    const w = this.t().digest.bars;
    return [
      { label: w.found, value: funnel.found },
      { label: w.passedTitle, value: funnel.passedTitle },
      { label: w.fetched, value: funnel.fetched },
      { label: w.passedFilters, value: funnel.passedFilters },
      { label: w.shortlisted, value: funnel.shortlisted },
      { label: w.applied, value: funnel.applied },
    ];
  });

  protected readonly reasons = computed<Bar[]>(() => {
    if (!this.month.hasValue()) return [];
    return this.month.value().rejectReasons.map((reason) => ({
      label: reasonLabel(this.t().shared.marks, reason),
      value: reason.count,
    }));
  });

  protected readonly attention = computed(() =>
    attentionItems(this.t(), this.i18n.formats(), this.pipeline.value()?.attention ?? []),
  );

  protected readonly sourceColumns = computed<readonly Column[]>(() => {
    const c = this.t().digest.columns;
    return [
      { key: 'name', header: c.name },
      { key: 'result', header: c.result, muted: true },
      { key: 'found', header: c.found, num: true },
      { key: 'fresh', header: c.fresh, num: true },
      { key: 'usage', header: c.usage },
      { key: 'next', header: c.next, muted: true },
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

  protected readonly error = computed(() => {
    const error = this.week.error() ?? this.month.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
}

/** A read that has its value or has failed. */
function answered(read: { hasValue(): boolean; status(): string }): boolean {
  return read.hasValue() || read.status() === 'error';
}

/** A source with its last run; without one, dashes. */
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
    next: [nextRun(t, f, source.nextRunAt, now), blockedWords(t.collect, source)]
      .filter(Boolean)
      .join(', '),
  };
  if (!last) {
    return { ...usage, status: 'idle', result: t.digest.noRunYet, found: '—', fresh: '—' };
  }
  return {
    ...usage,
    status: runStatus(last),
    result: runResult(t.collect, last),
    found: last.counters.found,
    fresh: last.counters.new,
  };
}

function nextRun(t: Catalog, f: Formats, at: string | null, now: Date): string {
  if (at === null || Date.parse(at) <= now.getTime()) return t.digest.anyTime;
  const date = new Date(at);
  const words = timeWords(f, date, now);
  return date.toDateString() === now.toDateString() ? t.digest.after(words) : words;
}
