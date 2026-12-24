import { WriteControl } from '../shared/writes';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { Router } from '@angular/router';
import { DuplicatePage, DuplicatePair, DuplicateVacancy, JournalVerdict } from '../api/duplicate';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { SideReads } from './side-reads';
import { CompareHost } from '../duplicates/compare-host';
import {
  decidedBy,
  decisionDay,
  decisionNote,
  percent,
  verdictPill,
} from '../duplicates/duplicate-words';
import { PairAction, pairActions, pairRequest, pairTie } from '../duplicates/pair-tie';
import { siteMarks } from '../duplicates/similar';
import { siteOf } from '../duplicates/similar-items';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay } from '../review/review-view';
import { injectCompareRoute } from '../routing/compare-route';
import { SiteMarks } from '../shared/compare/compare';
import { EmptyState } from '../shared/empty-state/empty-state';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StageProblems } from '../digest/stage-problems/stage-problems';
import { Pill } from '../shared/pill/pill';
import { NgTemplateOutlet } from '@angular/common';
import { phoneWidth } from '../evaluate/phone';
import { shownOnce } from '../shared/shown-once';
import { Pager } from '../shared/pager/pager';
import { Sheet } from '../shared/sheet/sheet';
import { statusPill } from '../shared/status-words';
import { Timeline, TimelineEvent } from '../shared/timeline/timeline';
import { Segment, Toolbar } from '../shared/toolbar/toolbar';
import { DuplicateList, DuplicateRow } from './duplicate-list/duplicate-list';
import { PostingBox, PostingView } from './posting-box/posting-box';
import { Formats, I18n } from '../i18n/i18n';
import type { Catalog } from '../i18n/en';

type SegmentId =
  'all' | 'merged' | 'doubtful' | 'parallel' | 'reposted' | 'not_duplicate' | 'split' | 'none';

/** The segments of the toolbar; the other verdicts are in a select beside them. */
const SEGMENTS: readonly SegmentId[] = ['all', 'merged', 'doubtful'];
const OTHERS: readonly SegmentId[] = ['parallel', 'reposted', 'not_duplicate', 'split'];

/** Every verdict but `none`: the checks that found no duplicate are shown only on demand. */
const FOUND: readonly JournalVerdict[] = [
  'merged',
  'merged_hidden',
  'parallel',
  'reposted',
  'doubtful',
  'not_duplicate',
  'split',
];

/** The verdicts of the latest decision a segment lists. */
export function segmentVerdicts(segment: SegmentId, withNone: boolean): JournalVerdict[] {
  if (segment === 'all') return withNone ? [] : [...FOUND];
  return segment === 'merged' ? ['merged', 'merged_hidden'] : [segment];
}

/** The pairs a segment lists, counted by the verdicts of their latest decision. */
export function segmentCount(
  counts: DuplicatePage['counts'],
  segment: SegmentId,
  withNone: boolean,
): number {
  const listed = segmentVerdicts(segment, withNone);
  // `All` with the pairs found different asks for no verdict: every one of them is listed.
  const verdicts = listed.length > 0 ? listed : (Object.keys(counts) as JournalVerdict[]);
  return verdicts.reduce((total, verdict) => total + counts[verdict], 0);
}

/** A pair as a row of the list. */
export function duplicateRow(
  t: Catalog,
  f: Formats,
  pair: DuplicatePair,
  sites: SiteMarks,
): DuplicateRow {
  const [first, second] = ordered(pair);
  const signals = pair.checked?.signals ?? pair.decision.signals;
  const placeOf = (vacancy: DuplicateVacancy | null) =>
    vacancy?.places.map((place) => place.id).join() || (vacancy?.city ?? '');
  const pill = verdictPill(t.duplicates, pair.decision.verdict);
  const w = t.collect.pairs;
  const day = decisionDay(f, pair.decision.at);
  const share = signals ? percent(signals.containment) : null;
  return {
    key: pair.decision.pairKey,
    sites: [
      siteOf(t.shared.unknownSite, sites, first?.sources[0]?.source),
      siteOf(t.shared.unknownSite, sites, second?.sources[0]?.source),
    ],
    role: first?.role ?? w.noLongerStored,
    otherRole: second && second.role !== first?.role ? second.role : null,
    company: first?.company ?? second?.company ?? t.shared.hiddenEmployer,
    location: first ?? { city: null, places: [], remoteSpelling: null, noPlaceSpelling: null },
    otherLocation: second && placeOf(second) !== placeOf(first) ? second : null,
    verdict: pill.text,
    tone: pill.tone,
    verdictHint: w.verdictHints[pair.decision.verdict],
    numbers: share ?? w.byYou,
    numbersHint: share ? w.share(share) : undefined,
    when: pair.decision.by === 'system' ? day : w.youOn(day),
  };
}

/** The two vacancies of a pair, the earlier found first; a vacancy no longer stored last. */
function ordered(pair: DuplicatePair): [DuplicateVacancy | null, DuplicateVacancy | null] {
  const { vacancy, other } = pair;
  if (vacancy === null || other === null) return [vacancy ?? other, null];
  return vacancy.discoveredAt <= other.discoveredAt ? [vacancy, other] : [other, vacancy];
}

/**
 * Collect → Duplicates: the last decision on every pair of the journal, filtered by its verdict only; the checks
 * that found no duplicate are hidden unless asked for. The pane shows the two postings, the earlier first, what the
 * user can do with them and every decision on the pair in words, newest first. The pair is in the query
 * (`?pair=`), Compare's other vacancy too (`?compare=`).
 */
@Component({
  selector: 'app-duplicates-page',
  imports: [
    Sheet,
    Toolbar,
    DuplicateList,
    Pager,
    EmptyState,
    PostingBox,
    Timeline,
    CompareHost,
    LoadProblem,
    StageProblems,
    Pill,
    NgTemplateOutlet,
    WriteControl,
  ],
  templateUrl: './duplicates-page.html',
  styleUrls: ['./duplicates-pane.css', './duplicates-page.css'],
})
export class DuplicatesPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly compareRoute = injectCompareRoute();
  protected readonly phone = phoneWidth();

  /** The pair key from the query; the first row when absent or not on this page. */
  readonly pair = input<string>();
  /** The other vacancy of Compare from the query. */
  readonly compare = input<string>();

  protected readonly segment = signal<SegmentId>('all');
  protected readonly withNone = signal(false);
  protected readonly page = linkedSignal({
    source: () => [this.segment(), this.withNone()],
    computation: () => 0,
  });
  protected readonly pairs = this.api.duplicates(() => ({
    verdicts: segmentVerdicts(this.segment(), this.withNone()),
    page: this.page(),
  }));
  private readonly sources = this.api.sources();
  private readonly sites = computed(() => siteMarks(readList(this.sources)));
  private readonly side = inject(SideReads, { optional: true })?.sideReads ?? [];

  private readonly items = computed(() => (this.pairs.hasValue() ? this.pairs.value().items : []));
  protected readonly rows = computed(() =>
    this.items().map((pair) =>
      duplicateRow(this.i18n.t(), this.i18n.formats(), pair, this.sites()),
    ),
  );
  protected readonly selected = computed(() => {
    const items = this.items();
    return items.find((pair) => pair.decision.pairKey === this.pair()) ?? items[0] ?? null;
  });
  protected readonly current = computed(() => this.selected()?.decision.pairKey ?? null);

  /** The counts of all verdicts, kept while another filter loads so the filters do not change their width. */
  private readonly counts = linkedSignal<
    DuplicatePage['counts'] | null,
    DuplicatePage['counts'] | null
  >({
    source: () => (this.pairs.hasValue() ? this.pairs.value().counts : null),
    computation: (counts, previous) => counts ?? previous?.value ?? null,
  });

  /** The pairs of a segment; `null` while not known and for none, as a zero is not printed. */
  private countOf(segment: SegmentId): number | null {
    const counts = this.counts();
    return counts ? segmentCount(counts, segment, this.withNone()) || null : null;
  }

  protected readonly segments = computed<Segment[]>(() =>
    SEGMENTS.map((id) => ({
      id,
      label: this.t().collect.pairs.segments[id],
      count: this.countOf(id),
    })),
  );

  /** The verdicts beyond the segments, `Different` among them while those pairs are shown. */
  protected readonly others = computed(() =>
    (this.withNone() ? [...OTHERS, 'none' as const] : OTHERS).map((id) => ({
      id,
      label: this.counted(this.t().collect.pairs.segments[id], this.countOf(id)),
    })),
  );
  /** `Show pairs found different (3)`. */
  protected readonly showDifferent = computed(() =>
    this.counted(this.t().collect.pairs.showDifferent, this.counts()?.none || null),
  );
  protected readonly other = computed(() =>
    SEGMENTS.includes(this.segment()) ? '' : this.segment(),
  );

  /** The list, its filters and the pane come together once the pairs, the sources and the pipeline answer. */
  protected readonly ready = shownOnce(
    () =>
      !this.pipeline.loading() &&
      (this.pairs.hasValue() || this.pairs.error() !== undefined) &&
      (this.sources.hasValue() || this.sources.error() !== undefined),
  );

  private readonly group = this.api.related(() => this.selected()?.vacancy?.id ?? null);
  private readonly log = this.api.duplicateDecisions(() => {
    const pair = this.selected();
    return pair ? { vacancyId: pair.decision.vacancyId, otherId: pair.decision.otherId } : null;
  });
  /** The entries as read; none while they load or failed to load. */
  private readonly logEntries = computed(() => (this.log.hasValue() ? this.log.value() : []));

  protected readonly busy = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);

  private readonly tie = computed(() => {
    const pair = this.selected();
    if (!pair?.vacancy || !pair.other) return null;
    const group = this.group.hasValue() ? this.group.value() : null;
    if (group?.id === pair.vacancy.id) return pairTie(pair.vacancy, pair.other, group.members);
    // Until the group answers, the tie is not known: a merged pair would offer Merge.
    return this.group.error() ? pairTie(pair.vacancy, pair.other, []) : null;
  });
  protected readonly actions = computed<PairAction[]>(() => {
    const tie = this.tie();
    return tie ? pairActions(tie) : [];
  });

  /** The pane is headed by the pair's title; the verdict is its pill, who decided and when the log below. */
  protected readonly heading = computed(() => {
    const pair = this.selected();
    if (!pair) return null;
    const [first] = ordered(pair);
    const pill = verdictPill(this.t().duplicates, pair.decision.verdict);
    return {
      title: first?.role ?? this.t().collect.pairs.noLongerStored,
      verdict: pill.text,
      tone: pill.tone,
      hint: this.t().collect.pairs.verdictHints[pair.decision.verdict],
    };
  });

  protected readonly postings = computed<PostingView[]>(() => {
    const pair = this.selected();
    if (!pair) return [];
    const [first, second] = ordered(pair);
    const merged = pair.decision.verdict === 'merged' || pair.decision.verdict === 'merged_hidden';
    const w = this.t().collect.pairs;
    return [
      first && this.posting(first, w.earlier),
      second && this.posting(second, merged ? w.mergedInto : w.later),
    ].filter((posting): posting is PostingView => posting !== null);
  });

  protected readonly events = computed<TimelineEvent[]>(() =>
    this.logEntries().map((decision) => ({
      date: decision.at,
      status: `${decidedBy(this.i18n.t().duplicates, decision)}: ${verdictPill(this.i18n.t().duplicates, decision.verdict).text.toLowerCase()}`,
      text: decisionNote(this.i18n.t().duplicates, decision),
    })),
  );

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.pairs, this.sources, this.group, this.log, ...this.side],
  );

  private counted(label: string, count: number | null): string {
    return count === null ? label : this.t().collect.pairs.counted(label, count);
  }

  protected chooseSegment(id: string): void {
    this.segment.set((id || 'all') as SegmentId);
  }

  /** Pairs found different leave the list, and their verdict the select, when they are hidden again. */
  protected showNone(on: boolean): void {
    this.withNone.set(on);
    if (!on && this.segment() === 'none') this.segment.set('all');
  }

  protected pick(key: string): void {
    this.message.set(null);
    void this.router.navigate([], { queryParams: { pair: key }, queryParamsHandling: 'merge' });
  }

  protected openVacancy(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected openCompare(): void {
    const pair = this.selected();
    if (pair?.vacancy && pair.other) this.compareRoute.open(pair.other.id);
  }

  protected closeCompare(): void {
    if (this.compare()) this.compareRoute.close();
  }

  /** After Compare changed the pair: the list and the pane read again. */
  protected reloadAll(): void {
    this.pairs.reload();
    this.group.reload();
    this.log.reload();
  }

  protected act(action: PairAction): void {
    if (this.busy()) return;
    const tie = this.tie();
    const request = tie ? pairRequest(this.api, tie, action) : null;
    if (!request) return;
    this.busy.set(true);
    this.message.set(null);
    request
      .then(
        () => {
          this.message.set({ kind: 'ok', text: this.i18n.t().duplicates.done[action] });
          this.pipeline.reload();
          this.reloadAll();
        },
        (error: unknown) =>
          this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) }),
      )
      .finally(() => this.busy.set(false));
  }

  private posting(vacancy: DuplicateVacancy, label: string): PostingView {
    const status = statusPill(this.i18n.t().shared, vacancy.status);
    return {
      id: vacancy.id,
      site: siteOf(this.i18n.t().shared.unknownSite, this.sites(), vacancy.sources[0]?.source),
      date: shortDay(this.i18n.formats(), vacancy.postedAt ?? vacancy.discoveredAt.slice(0, 10)),
      label,
      role: vacancy.role,
      company: vacancy.company ?? this.t().shared.hiddenEmployer,
      location: vacancy,
      status: status.text,
      tone: status.tone,
      href: `/vacancy/${encodeURIComponent(vacancy.id)}`,
    };
  }
}
