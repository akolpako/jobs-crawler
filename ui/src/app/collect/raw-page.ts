import { Component, computed, effect, inject, input, linkedSignal, untracked } from '@angular/core';
import { CompanyLogos } from '../api/company-logos';
import { Router } from '@angular/router';
import { JobsApi, VacancyQuery } from '../api/jobs-api';
import { COMPANY_BLOCKED, VacancySummary } from '../api/vacancy';
import { statusPill } from '../shared/status-words';
import type { Catalog } from '../i18n/en';
import { failedReads, readList } from '../api/failed-reads';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { Pager } from '../shared/pager/pager';
import { phoneWidth } from '../evaluate/phone';
import { Pill, PillTone } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { VacancyLocation } from '../api/place';
import { PlaceName } from '../shared/place/place';
import { Who } from '../shared/who/who';
import { SiteBadge } from '../shared/site-badge/site-badge';
import { placeText, shortDay } from '../review/review-view';
import { I18n } from '../i18n/i18n';
import { Chip } from '../shared/chip/chip';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { Tip } from '../shared/tip/tip';
import { shownOnce } from '../shared/shown-once';
import { offered, storedCountries } from './offered-sources';
import { SideReads } from './side-reads';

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

function segmentOf(id: string | undefined): SegmentId {
  return id !== undefined && id in SEGMENT_QUERY ? (id as SegmentId) : 'all';
}

/** A page of the address, counted from 1, as an index; the first for anything else. */
export function pageOf(text: string | undefined): number {
  const n = Number(text);
  return Number.isInteger(n) && n > 1 ? n - 1 : 0;
}

/** The index of `page`, or of the last page that has rows when `page` lies past it; the first for an empty list. */
export function pageWithin(page: number, size: number, total: number): number {
  return Math.min(page, Math.max(0, Math.ceil(total / size) - 1));
}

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
  /** The place in words, whole in the bubble of a cut one. */
  readonly place: string;
  /** Place and day under the company where the table leaves out their columns. */
  readonly narrow: string;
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
export function rawStatus(
  t: Catalog,
  vacancy: VacancySummary,
): {
  text: string;
  tone: PillTone;
  hint?: string;
} {
  const w = t.collect.raw;
  if (vacancy.status === 'discovered') return { text: w.segments.waiting, tone: 'violet' };
  if (vacancy.status === 'title_rejected') return { text: w.segments.title, tone: 'neutral' };
  if (vacancy.status === 'filtered' && vacancy.rules.includes(COMPANY_BLOCKED)) {
    return { text: w.segments.blocked, tone: 'warn' };
  }
  if (vacancy.status === 'fetched') return { text: w.withText, tone: 'ok' };
  if (vacancy.status === 'merged') {
    return { text: w.segments.merged, tone: 'violet', hint: w.mergedHint };
  }
  return { text: statusPill(t.shared, vacancy.status).text, tone: 'neutral' };
}

/** `no pass word` for a title dropped without a fail word: it has none of the pass words. */
export function titleWhy(t: Catalog, vacancy: VacancySummary): string {
  return vacancy.status === 'title_rejected' && !vacancy.titleMatch ? t.collect.raw.noPassWord : '';
}

/** Every card the sources returned, before and after evaluation, with the status and the matched title word. */
@Component({
  selector: 'app-raw-page',
  imports: [
    Sheet,
    Toolbar,
    DataTable,
    CellTemplate,
    Who,
    Pill,
    Pager,
    PlaceName,
    SiteBadge,
    Chip,
    Tip,
    LoadProblem,
    StageProblems,
  ],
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
    /* On a phone a short status keeps one line and a long one wraps once, so the role keeps its room. */
    @media (max-width: 599px) {
      .status {
        width: max-content;
        max-width: 96px;
      }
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
    .why {
      color: var(--muted);
      font-size: var(--t-meta);
    }
  `,
})
export class RawPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly phone = phoneWidth();
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  protected readonly logos = inject(CompanyLogos);

  /** A start of the collector from the query (`?run=`); only what it found. */
  readonly run = input<string>();
  /** The segment from the query (`?view=`); all cards when absent or unknown. */
  readonly view = input<string>();
  /** The source from the query (`?source=`); every source when absent. */
  readonly source = input<string>();
  /** The search from the query (`?q=`). */
  readonly q = input<string>();
  /** The page from the query (`?page=`), counted from 1; the first when absent. */
  readonly page = input<string>();

  protected readonly segment = linkedSignal<SegmentId>(() => segmentOf(this.view()));
  protected readonly chosenSource = linkedSignal(() => this.source() ?? '');
  protected readonly search = linkedSignal(() => this.q() ?? '');
  private readonly searched = linkedSignal(() => this.q() ?? '');
  protected readonly pageIndex = linkedSignal(() => pageOf(this.page()));

  protected readonly sources = this.api.sources();
  private readonly sourceList = computed(() => readList(this.sources));
  private readonly places = this.api.places();
  /** What the source filter offers; the source of the address stays in it, or the filter would not say it. */
  protected readonly sourceOptions = computed(() => {
    const countries = storedCountries(this.places.hasValue() ? this.places.value().places : []);
    const chosen = this.chosenSource();
    return this.sourceList().filter((s) => s.id === chosen || offered(s, countries));
  });
  private readonly side = inject(SideReads, { optional: true })?.sideReads ?? [];
  protected readonly vacancies = this.api.vacancies(() => ({
    ...SEGMENT_QUERY[this.segment()],
    launchId: this.run() ?? '',
    source: this.chosenSource(),
    q: this.searched(),
    page: this.pageIndex(),
  }));

  /**
   * Counts of the whole database from the pipeline; none while a run, source or search narrows the list, and no
   * zero is printed.
   */
  protected readonly segments = computed<Segment[]>(() => {
    const collect = this.pipeline.value()?.collect;
    const narrowed = !!(this.run() || this.chosenSource() || this.searched());
    const count = (n: number | undefined) => (narrowed ? null : n || null);
    const total =
      this.segment() === 'all' && this.vacancies.hasValue()
        ? this.vacancies.value().total
        : undefined;
    const w = this.t().collect.raw.segments;
    return [
      { id: 'all', label: w.all, count: count(total) },
      { id: 'waiting', label: w.waiting, count: count(collect?.waitingForText) },
      { id: 'title', label: w.title, count: count(collect?.titleRejected) },
      { id: 'blocked', label: w.blocked, count: count(collect?.companyBlocked) },
      { id: 'merged', label: w.merged, count: count(collect?.merged) },
    ];
  });

  protected readonly columns = computed<readonly Column[]>(() => {
    const c = this.t().collect.raw.columns;
    return [
      { key: 'vacancy', header: c.vacancy },
      { key: 'place', header: c.place, wide: true },
      { key: 'sites', header: c.sites, nowrap: true },
      { key: 'posted', header: c.posted, muted: true, nowrap: true, wide: true },
      { key: 'status', header: c.status },
    ];
  });

  protected readonly rows = computed<TableRow<RawRow>[]>(() => {
    if (!this.vacancies.hasValue()) return [];
    const badges = new Map(this.sourceList().map((s) => [s.id, s.badge]));
    const site = (id: string): Site => {
      const badge = badges.get(id);
      return {
        name: badge?.name ?? id,
        letter: badge?.letter ?? null,
        color: badge?.color ?? null,
      };
    };
    return this.vacancies.value().items.map((vacancy) => {
      const status = rawStatus(this.t(), vacancy);
      const place = placeText(this.i18n.t().shared.place.remote, vacancy);
      const posted = vacancy.postedAt ? shortDay(this.i18n.formats(), vacancy.postedAt) : '';
      return {
        key: vacancy.id,
        data: {
          role: vacancy.role,
          company: vacancy.company,
          logo: this.logos.logo(vacancy.companyId),
          location: vacancy,
          place,
          narrow: [place, posted].filter(Boolean).join(' · '),
          url: vacancy.sources[0]?.url ?? null,
          sites: [...new Set(vacancy.sources.map((ref) => ref.source))].map(site),
          posted,
          status: status.text,
          tone: status.tone,
          hint: status.hint ?? null,
          word: vacancy.titleMatch ?? '',
          why: titleWhy(this.t(), vacancy),
        },
      };
    });
  });

  /** The page of the address lies past the last one: the answer is empty and its range would be wrong. */
  protected readonly pastTheEnd = computed(() => {
    if (!this.vacancies.hasValue()) return false;
    const { size, total } = this.vacancies.value();
    return pageWithin(this.pageIndex(), size, total) !== this.pageIndex();
  });

  /** The filters and the table come together once the list, its sources, the places and the counts answer. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      (this.vacancies.hasValue() || this.vacancies.error() !== undefined) &&
      (this.sources.hasValue() || this.sources.error() !== undefined) &&
      (this.places.hasValue() || this.places.error() !== undefined),
  );

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.vacancies, this.sources, this.places, ...this.side],
  );

  constructor() {
    // A page past the end, from an old link or a list that has shrunk, turns into the last page that has rows.
    effect(() => {
      if (!this.pastTheEnd() || !this.vacancies.hasValue()) return;
      const { size, total } = this.vacancies.value();
      this.pageIndex.set(pageWithin(untracked(this.pageIndex), size, total));
    });
    effect((onCleanup) => {
      const text = this.search();
      const timer = setTimeout(() => {
        if (text === this.searched()) return;
        this.searched.set(text);
        this.pageIndex.set(0);
      }, SEARCH_DEBOUNCE_MS);
      onCleanup(() => clearTimeout(timer));
    });
    // The address keeps the filters and the page, so a reload and Back show the same list.
    effect(() => {
      const query = {
        view: this.segment() === 'all' ? null : this.segment(),
        source: this.chosenSource() || null,
        q: this.searched() || null,
        page: this.pageIndex() > 0 ? String(this.pageIndex() + 1) : null,
      };
      untracked(() => this.keep(query));
    });
  }

  protected chooseSegment(id: string): void {
    this.segment.set(segmentOf(id));
    this.pageIndex.set(0);
  }

  protected chooseSource(id: string): void {
    this.chosenSource.set(id);
    this.pageIndex.set(0);
  }

  protected clearRun(): void {
    this.pageIndex.set(0);
    this.keep({ run: null, page: null });
  }

  private keep(query: Record<string, string | null>): void {
    void this.router.navigate([], {
      queryParams: query,
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
