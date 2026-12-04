import { Component, computed, effect, inject, input, linkedSignal, signal } from '@angular/core';
import { CompanyLogos } from '../api/company-logos';
import { Router } from '@angular/router';
import { JobsApi, VacancyQuery } from '../api/jobs-api';
import { COMPANY_BLOCKED, VacancySummary } from '../api/vacancy';
import { keyLabel } from '../shared/key-label';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Pager } from '../shared/pager/pager';
import { Pill, PillTone } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { VacancyLocation } from '../api/place';
import { PlaceName } from '../shared/place/place';
import { Who } from '../shared/who/who';
import { SiteBadge } from '../shared/site-badge/site-badge';
import { placeText, shortDay } from '../review/review-view';
import { I18n } from '../i18n/i18n';

/** How long the search waits for the user to stop typing. */
export const SEARCH_DEBOUNCE_MS = 300;

type SegmentId = 'all' | 'waiting' | 'title' | 'blocked' | 'merged';

const SEGMENT_QUERY: Record<SegmentId, Pick<VacancyQuery, 'status' | 'criterion'>> = {
  all: { status: [] },
  waiting: { status: ['discovered'] },
  title: { status: ['title_rejected'] },
  blocked: { status: ['filtered'], criterion: COMPANY_BLOCKED },
  merged: { status: ['merged'] },
};

/** A site of a posting: its name, and the letter and colour of its adapter (`null` without one). */
export interface Site {
  readonly name: string;
  readonly letter: string | null;
  readonly color: string | null;
}

/** A raw vacancy in the table. */
export interface RawRow {
  readonly role: string;
  readonly company: string | null;
  /** The company's logo; `null` for the initials. */
  readonly logo: string | null;
  readonly location: VacancyLocation;
  /** The place in words, whole in the tooltip of a cut one. */
  readonly place: string;
  readonly url: string | null;
  /** The sites of its postings, as their adapters show them. */
  readonly sites: readonly Site[];
  readonly posted: string;
  readonly status: string;
  readonly tone: PillTone;
  /** What the status means, when its name does not say it all. */
  readonly hint: string | null;
  /** The fail word of the title rules; empty for none. */
  readonly word: string;
  /** Why the title was dropped without a fail word; empty otherwise. */
  readonly why: string;
}

/** How the Collect stage sees a vacancy's status. */
export function rawStatus(vacancy: VacancySummary): {
  text: string;
  tone: PillTone;
  hint?: string;
} {
  if (vacancy.status === 'discovered') return { text: 'Waiting for text', tone: 'violet' };
  if (vacancy.status === 'title_rejected') return { text: 'Dropped by title', tone: 'neutral' };
  if (vacancy.status === 'filtered' && vacancy.rules.includes(COMPANY_BLOCKED)) {
    return { text: 'Blocked company', tone: 'warn' };
  }
  if (vacancy.status === 'fetched') return { text: 'With text', tone: 'ok' };
  if (vacancy.status === 'merged') {
    return {
      text: 'Merged',
      tone: 'violet',
      hint: 'Merged with an earlier posting: part of that vacancy, not evaluated on its own',
    };
  }
  return { text: keyLabel(vacancy.status), tone: 'neutral' };
}

/** `no pass word` for a title dropped without a fail word: it has none of the pass words. */
export function titleWhy(vacancy: VacancySummary): string {
  return vacancy.status === 'title_rejected' && !vacancy.titleMatch ? 'no pass word' : '';
}

/** Every card the sources returned, before and after evaluation, with the status and the matched title word. */
@Component({
  selector: 'app-raw-page',
  imports: [Sheet, Toolbar, DataTable, CellTemplate, Who, Pill, Pager, PlaceName, SiteBadge],
  templateUrl: './raw-page.html',
  styles: `
    .run-filter {
      display: inline-flex;
      align-items: center;
      gap: 6px;
    }
    .run-filter .btn {
      padding: 4px 10px;
    }
    .message {
      margin-top: 12px;
    }
    .status {
      display: inline-flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 4px 6px;
    }
    .place {
      display: block;
      max-width: 84px;
      overflow: hidden;
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    .sites {
      display: inline-flex;
      gap: 4px;
    }
    .status code {
      overflow-wrap: anywhere;
    }
    .why {
      color: var(--muted);
      font-size: var(--t-meta);
    }
  `,
})
export class RawPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  protected readonly logos = inject(CompanyLogos);

  /** A start of the collector from the query (`?run=`); only what it found. */
  readonly run = input<string>();

  protected readonly segment = signal<SegmentId>('all');
  protected readonly source = signal('');
  protected readonly search = signal('');
  private readonly q = signal('');

  /** Back to the first page whenever a filter changes. */
  protected readonly page = linkedSignal({
    source: () => [this.segment(), this.source(), this.q(), this.run()],
    computation: () => 0,
  });

  protected readonly sources = this.api.sources();
  protected readonly vacancies = this.api.vacancies(() => ({
    ...SEGMENT_QUERY[this.segment()],
    launchId: this.run() ?? '',
    source: this.source(),
    q: this.q(),
    page: this.page(),
  }));

  /** Counts of the whole database from the pipeline; none while a run, source or search narrows the list. */
  protected readonly segments = computed<Segment[]>(() => {
    const collect = this.pipeline.value()?.collect;
    const narrowed = !!(this.run() || this.source() || this.q());
    const count = (n: number | undefined) => (narrowed || n === undefined ? null : n);
    const total =
      this.segment() === 'all' && this.vacancies.hasValue()
        ? this.vacancies.value().total
        : undefined;
    return [
      { id: 'all', label: 'All', count: count(total) },
      { id: 'waiting', label: 'Waiting for text', count: count(collect?.waitingForText) },
      { id: 'title', label: 'Dropped by title', count: count(collect?.titleRejected) },
      { id: 'blocked', label: 'Blocked company', count: count(collect?.companyBlocked) },
      { id: 'merged', label: 'Merged', count: count(collect?.merged) },
    ];
  });

  protected readonly columns: readonly Column[] = [
    { key: 'vacancy', header: 'Vacancy' },
    { key: 'place', header: 'Place' },
    { key: 'sites', header: 'Source', nowrap: true },
    { key: 'posted', header: 'Posted', muted: true, nowrap: true },
    { key: 'status', header: 'Status' },
  ];

  protected readonly rows = computed<TableRow<RawRow>[]>(() => {
    if (!this.vacancies.hasValue()) return [];
    const badges = new Map(this.sources.value().map((s) => [s.id, s.badge]));
    const site = (id: string): Site => {
      const badge = badges.get(id);
      return {
        name: badge?.name ?? id,
        letter: badge?.letter ?? null,
        color: badge?.color ?? null,
      };
    };
    return this.vacancies.value().items.map((vacancy) => {
      const status = rawStatus(vacancy);
      return {
        key: vacancy.id,
        data: {
          role: vacancy.role,
          company: vacancy.company,
          logo: this.logos.logo(vacancy.companyId),
          location: vacancy,
          place: placeText(this.i18n.t().shared.place.remote, vacancy),
          url: vacancy.sources[0]?.url ?? null,
          sites: [...new Set(vacancy.sources.map((ref) => ref.source))].map(site),
          posted: vacancy.postedAt ? shortDay(this.i18n.formats(), vacancy.postedAt) : '—',
          status: status.text,
          tone: status.tone,
          hint: status.hint ?? null,
          word: vacancy.titleMatch ?? '',
          why: titleWhy(vacancy),
        },
      };
    });
  });

  protected readonly error = computed(() => {
    const error = this.vacancies.error();
    return error ? problemMessage(error) : null;
  });

  constructor() {
    effect((onCleanup) => {
      const text = this.search();
      const timer = setTimeout(() => this.q.set(text), SEARCH_DEBOUNCE_MS);
      onCleanup(() => clearTimeout(timer));
    });
  }

  protected chooseSegment(id: string): void {
    this.segment.set(id as SegmentId);
  }

  protected clearRun(): void {
    void this.router.navigate([], { queryParams: { run: null }, queryParamsHandling: 'merge' });
  }
}
