import { CompanyLogos } from '../api/company-logos';
import {
  Component,
  computed,
  viewChild,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { Router } from '@angular/router';
import { openPlace, placeLink } from '../routing/place-link';
import { JobsApi } from '../api/jobs-api';
import { DUPLICATES_LIST, REJECTED_LIST, ReviewList, ReviewRow, WATCH_LIST } from '../api/review';
import { StatusDecision, VacancyDetail } from '../api/vacancy';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CompareHost } from '../duplicates/compare-host';
import { beforeTheLog, decisionSentence } from '../duplicates/duplicate-words';
import { Similar, siteMarks } from '../duplicates/similar';
import { injectCompareRoute } from '../routing/compare-route';
import { EmptyState } from '../shared/empty-state/empty-state';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { KeyHint, KeyHints } from '../shared/key-hints/key-hints';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { ListNav, ListNavItem } from './list-nav/list-nav';
import { ReviewProgress } from './review-progress/review-progress';
import { DuplicatePreview } from './duplicate-preview/duplicate-preview';
import { VacancyList } from './vacancy-list/vacancy-list';
import {
  PreviewList,
  PreviewState,
  VacancyPreview,
  WatchAction,
} from './vacancy-preview/vacancy-preview';
import { Outcome } from './vacancy-row/vacancy-row';
import { ignoredKey } from '../shared/keys';
import { heldKey, Writes } from '../shared/writes';
import { arrangeLists, home, Move } from './review-moves';
import { I18n } from '../i18n/i18n';
import { reasonLabel } from '../shared/mark-words';
import { listNamed } from './review-view';

/** From here Review shows three columns: lists, rows and the pane; below it is a phone, and the row expands. */
export const WIDE_QUERY = '(min-width: 900px)';

/** The lists that are not bands: they do not count in the progress. */
const OTHER_LISTS: ReadonlySet<string> = new Set([WATCH_LIST, DUPLICATES_LIST, REJECTED_LIST]);

/** Keys that move through the page and keep repeating while held; every other key acts once per press. */
const MOVING_KEYS: readonly string[] = ['j', 'k', 'h', 'l', 'ArrowUp', 'ArrowDown'];

/**
 * A click this soon after the click that started a write, and this near it, is the rest of the same press: the
 * second click of a double click, the second tap of a double tap. The usual double-click time of a desktop, and a
 * finger's slop.
 */
export const FOLLOW_UP_MS = 500;
const FOLLOW_UP_PX = 32;

/** Where and when a click landed, by `performance.now()`. */
interface Press {
  readonly x: number;
  readonly y: number;
  readonly at: number;
}

/** The target of the writes on one vacancy: its decision and the undo of it. */
function target(id: string): string {
  return `vacancy:${id}`;
}

/** Lists switched by number keys. */
const NUMBERED_LISTS = 9;

/** A decision of the open list: what the row says, what it changed and how it is taken back. */
interface Decided {
  readonly outcome: Outcome;
  readonly move: Move;
  /** The move of the visit before it; `undefined` when the vacancy was as the server sent it. */
  readonly before: Move | undefined;
  /** The change that takes it back; `null` for a pair kept apart. */
  readonly undo: ((id: string) => Promise<VacancyDetail>) | null;
  /** A merge: Split takes it back, the row stays decided and nothing links the two any more. */
  readonly split?: boolean;
}

/** What an empty list says. */
interface Cleared {
  readonly title: string;
  readonly text: string;
  readonly kind: 'done' | 'empty';
  readonly next: ReviewList | null;
  readonly nextLeft: number;
}

/**
 * The Review stage: the lists of new vacancies by band of the score and the watch list, decided with the keyboard,
 * the possible duplicates, merged or kept apart with buttons only, and the vacancies rejected in the last 30 days.
 * The page owns the state: the list (query parameter), the current row, the open reason picker, the decisions of the
 * open list and where this visit moved each vacancy. A decided row stays, dimmed, until the list is left, and `u` takes
 * the last decision back; decisions show at once and roll back when the server refuses them.
 */
@Component({
  selector: 'app-review-page',
  imports: [
    SidePanel,
    StageHint,
    Sheet,
    KeyHints,
    EmptyState,
    LoadProblem,
    ListNav,
    ReviewProgress,
    VacancyList,
    VacancyPreview,
    DuplicatePreview,
    Similar,
    CompareHost,
  ],
  templateUrl: './review-page.html',
  styleUrl: './review-page.css',
  host: { class: 'screen', '(document:keydown)': 'onKey($event)' },
})
export class ReviewPage {
  private readonly api = inject(JobsApi);
  protected readonly logos = inject(CompanyLogos);
  /** The logo of a row's company, for the rows without a score. */
  protected readonly logoOf = (companyId: string | null): string | null =>
    this.logos.logo(companyId);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly compareRoute = injectCompareRoute();
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly writes = inject(Writes);
  private readonly destroyRef = inject(DestroyRef);
  /**
   * A request on the vacancy is in flight: its controls take no press. Deciding another vacancy is never held up.
   */
  protected readonly busy = (id: string): boolean => this.writes.has(target(id));
  /**
   * The last click on the page, and the one that started the last write; `null` for none or a write from a key.
   * Fields of the view, not signals: nothing is drawn from them.
   */
  private lastClick: Press | null = null;
  private writeClick: Press | null = null;

  /** The list key from the query (`?list=`), so switching lists keeps the page; absent, the first one with rows. */
  readonly list = input<string>();
  /** The other vacancy of Compare, from the query. */
  readonly compare = input<string>();

  protected readonly review = this.api.review();
  /** Loaded once per visit, so the numbers of the reasons stay put while the user works through the lists. */
  private readonly rejectReasons = this.api.rejectReasons();
  private readonly sources = this.api.sources();

  /** Where this visit moved each vacancy, by id. */
  private readonly moves = signal<Readonly<Record<string, Move>>>({});
  /** The decisions taken in a list, in the order taken; they count only while that list is open. */
  private readonly taken = signal<{
    readonly list: string | null;
    readonly items: Readonly<Record<string, Decided>>;
  }>({ list: null, items: {} });
  protected readonly rejecting = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly wide = signal(true);

  /** The lists as the server sent them; they stay as they are for the visit. */
  private readonly sent = computed<readonly ReviewList[]>(() => {
    const t = this.t();
    return this.review.hasValue()
      ? this.review.value().lists.map((list) => listNamed(t.review, list))
      : [];
  });

  /** The list the address names, else the first one the server sent with rows to decide. */
  private readonly selectedKey = computed(() => {
    const sent = this.sent();
    const named = this.list();
    if (sent.some((list) => list.key === named)) return named!;
    const due = sent.find((list) => list.key !== REJECTED_LIST && list.rows.length > 0);
    return (due ?? sent.at(0))?.key ?? null;
  });

  /** The decisions of the open list: leaving a list takes its decided rows away. */
  private readonly decisions = computed(() => {
    const taken = this.taken();
    return taken.list === this.selectedKey() ? taken.items : {};
  });

  protected readonly lists = computed(() => {
    const decided = new Set(Object.keys(this.decisions()));
    return arrangeLists(this.sent(), this.moves(), { list: this.selectedKey(), ids: decided });
  });

  protected readonly selected = computed(
    () => this.lists().find((list) => list.key === this.selectedKey()) ?? null,
  );

  protected readonly outcomes = computed(() => {
    const keyed = this.lastDecided()?.id;
    return Object.fromEntries(
      Object.entries(this.decisions()).map(([id, d]) => [
        id,
        { ...d.outcome, undo: d.undo !== null, split: d.split === true, key: id === keyed },
      ]),
    );
  });

  private readonly open = (row: ReviewRow) => !(row.id in this.decisions());
  private readonly left = (list: ReviewList) => list.rows.filter(this.open).length;
  /** Rows that wait for a decision: none in Rejected. */
  private readonly due = (list: ReviewList) => (list.key === REJECTED_LIST ? 0 : this.left(list));

  protected readonly navItems = computed<ListNavItem[]>(() =>
    this.lists().map((list) => navItem(list, this.left(list), this.t().review.bandMarks)),
  );

  /** Vacancies of the bands: all of this visit, and those still to decide. */
  protected readonly progress = computed(() => {
    const bands = (lists: readonly ReviewList[]) =>
      lists.filter((list) => !OTHER_LISTS.has(list.key)).flatMap((list) => list.rows);
    const shown = bands(this.lists());
    const ids = new Set([...bands(this.sent()), ...shown].map((row) => row.id));
    return { total: ids.size, left: shown.filter(this.open).length };
  });

  /** The first open row of the list until the user moves; kept while it is in the list. */
  protected readonly current = linkedSignal<ReviewList | null, string | null>({
    source: this.selected,
    computation: (list, previous) => {
      const rows = list?.rows ?? [];
      const kept = previous?.value && rows.some((row) => row.id === previous.value);
      return kept ? previous.value : (rows.find(this.open)?.id ?? null);
    },
  });

  protected readonly currentRow = computed(
    () => this.selected()?.rows.find((row) => row.id === this.current()) ?? null,
  );

  /** The last decision of the open list that can be taken back; the empty state offers it. */
  private readonly lastDecided = computed(() => {
    const decided = Object.entries(this.decisions()).filter(([, d]) => d.undo !== null);
    const id = decided.at(-1)?.[0];
    return this.selected()?.rows.find((row) => row.id === id) ?? null;
  });

  /** What the list says when nothing in it is left to decide; `null` while something is. */
  protected readonly cleared = computed<Cleared | null>(() => {
    const list = this.selected();
    if (!list || this.left(list) > 0) return null;
    const next = this.nextOpenList(list.key);
    const nextLeft = next ? this.left(next) : 0;
    const w = this.t().review;
    if (list.key === REJECTED_LIST) {
      return {
        title: w.nothingRejected,
        text: w.nothingRejectedText,
        kind: 'empty',
        next,
        nextLeft,
      };
    }
    const emptyAtStart =
      Object.keys(this.decisions()).length === 0 &&
      this.sent().find((sent) => sent.key === list.key)?.rows.length === 0;
    if (emptyAtStart) {
      return {
        title: w.nothingYet,
        text: w.nothingYetText,
        kind: 'empty',
        next,
        nextLeft,
      };
    }
    return {
      title: w.clear(list.name),
      text: next ? w.nothingLeftHere : w.nothingLeft,
      kind: 'done',
      next,
      nextLeft,
    };
  });

  /** The decision the Undo of a cleared list takes back is still being sent, or taken back. */
  protected readonly undoBusy = computed(() => {
    const row = this.lastDecided();
    return row !== null && this.busy(row.id);
  });

  protected readonly undoLabel = computed(() => {
    const row = this.lastDecided();
    if (!row) return undefined;
    const w = this.t().review;
    return this.decisions()[row.id]?.split ? w.splitRole(row.role) : w.undoRole(row.role);
  });

  protected readonly detail = this.api.vacancy(() => this.currentRow()?.id ?? null);
  protected readonly company = this.api.company(() => this.currentRow()?.companyId ?? null);
  protected readonly companyFailed = failedReads(
    () => this.t().problem,
    () => [this.company],
  );
  protected readonly reasons = computed(() => readList(this.rejectReasons));
  /** The possible duplicates have buttons only: `s` and `x` do nothing there. */
  protected readonly onDuplicates = computed(() => this.selected()?.key === DUPLICATES_LIST);
  protected readonly onRejected = computed(() => this.selected()?.key === REJECTED_LIST);
  /** The list shows rows to pick from: only then does an empty pane say that nothing is picked. */
  protected readonly selectable = computed(
    () => !this.cleared() && (this.selected()?.rows.length ?? 0) > 0,
  );
  protected readonly dedupThreshold = computed(() =>
    this.review.hasValue() ? this.review.value().dedupThreshold : 1,
  );
  /** The group of the current row, for "N similar ▾"; not read on the possible duplicates. */
  protected readonly related = this.api.related(() => {
    const row = this.currentRow();
    return row && !this.onDuplicates() ? row.id : null;
  });
  protected readonly group = computed(() =>
    this.related.hasValue() ? this.related.value() : null,
  );
  private readonly sourceList = computed(() => readList(this.sources));
  protected readonly sites = computed(() => siteMarks(this.sourceList()));
  /** The journal of the current pair of the possible duplicates, for the sentence why. */
  private readonly pairLog = this.api.duplicateDecisions(() => {
    const row = this.currentRow();
    const original = row?.duplicate;
    return row && original && this.onDuplicates()
      ? { vacancyId: row.id, otherId: original.id }
      : null;
  });
  /** The entries as read; none while they load or failed to load. */
  private readonly pairLogEntries = computed(() =>
    this.pairLog.hasValue() ? this.pairLog.value() : [],
  );
  /** A link made before the journal has no entry: only its similarity of that day is known. */
  private readonly beforeTheLog = computed(
    () => this.pairLog.hasValue() && this.pairLog.value().length === 0,
  );
  protected readonly pairWhy = computed(() => {
    const original = this.currentRow()?.duplicate;
    const w = this.t().duplicates;
    if (original && this.beforeTheLog()) return beforeTheLog(w, original.similarity);
    const checked = [...this.pairLogEntries()].reverse().find((entry) => entry.signals !== null);
    return checked ? decisionSentence(w, checked) : null;
  });
  protected readonly pairHref = computed(() => {
    const row = this.currentRow();
    const original = row?.duplicate;
    if (!row || !original || this.beforeTheLog()) return null;
    const key = row.id < original.id ? `${row.id}:${original.id}` : `${original.id}:${row.id}`;
    return `/collect/duplicates?pair=${encodeURIComponent(key)}`;
  });
  private readonly similar = viewChild(Similar);
  /** The row Compare was opened from, kept while it is open: deciding moves the current row on. */
  protected readonly compareBase = signal<string | null>(null);

  protected readonly sourceNames = computed(() =>
    Object.fromEntries(this.sourceList().map((s) => [s.id, s.badge?.name ?? s.id])),
  );

  /** What the pane offers for the current row. */
  protected readonly previewState = computed<PreviewState>(() => {
    const row = this.currentRow();
    const decided = row ? this.decisions()[row.id] : undefined;
    const last = this.lastDecided();
    if (decided) {
      const undo = decided.undo !== null;
      return { kind: 'decided', text: decided.outcome.text, undo, key: last?.id === row?.id };
    }
    if (row?.rejection && this.onRejected())
      return { kind: 'rejected', rejection: row.rejection, key: !last };
    return { kind: 'open' };
  });

  /** Watch on an open row of a band; Unwatch on an open row of the watch list. */
  protected readonly watchAction = computed<WatchAction>(() => {
    const row = this.currentRow();
    const list = this.selected();
    if (!row || !list || !this.open(row)) return null;
    if (row.watched) return list.key === WATCH_LIST ? 'unwatch' : null;
    return OTHER_LISTS.has(list.key) ? null : 'watch';
  });

  /** The list the pane explains the row by: a row of Rejected or of the watch list by the band of its score. */
  protected readonly previewList = computed<PreviewList | null>(() => {
    const list = this.selected();
    const row = this.currentRow();
    if (!list || !row || (list.key !== REJECTED_LIST && list.key !== WATCH_LIST)) return list;
    return this.lists().find((band) => band.key === row.group) ?? list;
  });

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.review, this.sources, this.rejectReasons],
  );
  /** The vacancy of the current row has a problem line of its own, where its text would be. */
  protected readonly detailFailed = failedReads(
    () => this.t().problem,
    () => [this.detail],
  );

  protected readonly hints = computed<readonly KeyHint[]>(() => {
    const w = this.t().review.keys;
    return [
      { keys: ['j', 'k'], label: w.move },
      { keys: ['h', 'l'], label: w.list },
      { keys: ['s'], label: w.shortlist },
      { keys: ['x'], label: w.reject },
      { keys: ['w'], label: w.watch },
      { keys: ['u'], label: w.undo },
      { keys: ['o'], label: w.open },
      { keys: ['r'], label: w.similar },
    ];
  });

  constructor() {
    const media = typeof matchMedia === 'function' ? matchMedia(WIDE_QUERY) : null;
    if (media) {
      this.wide.set(media.matches);
      const listener = (event: MediaQueryListEvent) => this.wide.set(event.matches);
      media.addEventListener('change', listener);
      inject(DestroyRef).onDestroy(() => media.removeEventListener('change', listener));
    }
    this.swallowFollowUpClicks();
    // Leaving a list forgets its decisions, so they are gone when the user comes back, and closes the picker.
    let shown: string | null = null;
    effect(() => {
      const key = this.selectedKey();
      if (key === shown) return;
      shown = key;
      untracked(() => {
        this.taken.set({ list: key, items: {} });
        this.rejecting.set(false);
      });
    });
  }

  /**
   * A decision redraws the row and the pane at once, so a link, a menu or a button of the next vacancy may now stand
   * under the pointer. The second click of a double click or a double tap that started a write does nothing, whatever
   * it lands on. Capture: before any control of the page sees it.
   */
  private swallowFollowUpClicks(): void {
    const page = this.host.nativeElement;
    const click = (event: MouseEvent) => {
      const press = { x: event.clientX, y: event.clientY, at: performance.now() };
      if (follows(this.writeClick, press)) {
        event.preventDefault();
        event.stopImmediatePropagation();
        return;
      }
      this.lastClick = press;
    };
    page.addEventListener('click', click, true);
    this.destroyRef.onDestroy(() => page.removeEventListener('click', click, true));
  }

  /** Starts the write of a vacancy unless one runs on it already. */
  private write(id: string, action: () => Promise<void>): void {
    void this.writes.run(target(id), () => {
      // The click that started it, if a click did: a key leaves the last click long past.
      this.writeClick = soonAfter(this.lastClick, performance.now()) ? this.lastClick : null;
      return action();
    });
  }

  protected selectList(key: string): void {
    void this.router.navigate(['/review'], { queryParams: { list: key } });
  }

  protected selectRow(id: string): void {
    this.current.set(id);
    this.rejecting.set(false);
  }

  /** Undo on a decided row: takes its decision back. */
  protected undoRow(id: string): void {
    const row = this.selected()?.rows.find((r) => r.id === id);
    if (row) this.takeBack(row);
  }

  protected shortlist(): void {
    if (this.onDuplicates() || this.onRejected()) return;
    this.settle(
      (row) => this.api.setStatus(row.id, { status: 'shortlisted' }),
      { text: this.t().review.shortlisted, tone: 'ok' },
      { status: 'shortlisted' },
      this.status({ status: 'new' }),
    );
  }

  /** `w` and the Watch and Unwatch buttons: moves the current row between its band and the watch list. */
  protected toggleWatch(): void {
    const action = this.watchAction();
    if (action === 'watch') this.watch();
    if (action === 'unwatch') this.unwatch();
  }

  protected watch(): void {
    if (this.watchAction() !== 'watch') return;
    this.settle(
      (row) => this.api.setWatched(row.id, true),
      { text: this.t().review.watched, tone: 'ok' },
      { status: 'watched' },
      (id) => this.api.setWatched(id, false),
    );
  }

  protected unwatch(): void {
    const row = this.currentRow();
    if (!row || this.watchAction() !== 'unwatch') return;
    const w = this.t().review;
    const band = this.lists().find((list) => list.key === row.group)?.name ?? w.itsBand;
    const text =
      row.companyWatched && row.company ? w.unwatchedCompany(band, row.company) : w.unwatched(band);
    this.settle(
      (open) => this.api.setWatched(open.id, false),
      { text, tone: 'ok' },
      { status: 'unwatched' },
      (id) => this.api.setWatched(id, true),
    );
  }

  protected startReject(): void {
    if (this.currentRow() && !this.onDuplicates() && !this.onRejected()) this.rejecting.set(true);
  }

  /** Merges the current pair at once; Split on the decided row takes it back. */
  protected merge(): void {
    this.settle(
      (row) => this.api.mergeVacancy(row.id),
      { text: this.t().review.merged, tone: 'ok' },
      { status: 'merged' },
      (id) => this.api.splitVacancy(id),
      true,
    );
  }

  protected openOther(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected compareWith(otherId: string): void {
    this.compareBase.set(this.currentRow()?.id ?? null);
    this.compareRoute.open(otherId);
  }

  protected compareDuplicate(): void {
    const row = this.currentRow();
    const original = row?.duplicate;
    if (!row || !original) return;
    this.compareBase.set(row.id);
    this.compareRoute.open(original.id);
  }

  protected closeCompare(): void {
    if (this.compare()) this.compareRoute.close();
  }

  protected openDecisions(): void {
    const href = this.pairHref();
    if (href) void this.router.navigateByUrl(href);
  }

  /**
   * After Compare merged, split or kept apart: the group and the journal are read again; the lists stay as the server
   * sent them for this visit.
   */
  protected reloadAfterCompare(): void {
    this.related.reload();
    this.pairLog.reload();
  }

  /** `r`: the menu of similar postings of the current row. */
  private openSimilar(): void {
    this.similar()?.open();
  }

  protected notDuplicate(): void {
    this.settle(
      (row) => this.api.notDuplicate(row.id),
      { text: this.t().review.kept, tone: 'no' },
      { status: 'unpaired' },
      null,
    );
  }

  protected reject(reason: string): void {
    const found = this.reasons().find((r) => r.key === reason);
    const label = found ? reasonLabel(this.t().shared.marks, found) : reason;
    const at = new Date().toISOString();
    this.settle(
      (row) => this.api.setStatus(row.id, { status: 'rejected', reason }),
      { text: this.t().review.rejected(label.toLowerCase()), tone: 'no' },
      { status: 'rejected', rejection: { reason, label, at, prepared: false } },
      this.status({ status: 'new' }),
    );
  }

  /**
   * `u` and the Undo of a cleared list: takes back the last decision of the open list that can be, wherever the
   * selection is. With none, it does what the pane offers for the current row.
   */
  protected undoLast(): void {
    const last = this.lastDecided();
    if (last) this.takeBack(last);
    else this.back();
  }

  /** Undo on the decided row of the pane, or Back to Review on a rejected vacancy of Rejected. */
  protected back(): void {
    const row = this.currentRow();
    if (!row) return;
    if (!this.open(row)) {
      this.takeBack(row);
      return;
    }
    const rejection = row.rejection;
    if (!this.onRejected() || !rejection || rejection.prepared) return;
    const w = this.t().review;
    const band = this.lists().find((list) => list.key === home(row))?.name ?? w.title;
    this.settle(
      (open) => this.api.setStatus(open.id, { status: 'new' }),
      { text: w.backIn(band), tone: 'ok' },
      { status: 'new' },
      this.status({ status: 'rejected', reason: rejection.reason }),
    );
  }

  protected readonly placeLink = placeLink;

  protected openPlace(placeId: string): void {
    openPlace(this.router, placeId);
  }

  protected openVacancy(): void {
    const row = this.currentRow();
    if (row) void this.router.navigate(['/vacancy', row.id]);
  }

  protected goNext(): void {
    const next = this.cleared()?.next;
    if (next) this.selectList(next.key);
  }

  /** Marks the row decided at once, moves on, and rolls back with a notice when the server refuses. */
  private settle(
    request: (row: ReviewRow) => Promise<VacancyDetail>,
    outcome: Outcome,
    move: Move,
    undo: Decided['undo'],
    split = false,
  ): void {
    const row = this.currentRow();
    if (!row || !this.open(row)) return;
    this.write(row.id, async () => {
      const decided: Decided = {
        outcome,
        move: keepingWatch(move, row),
        before: this.moves()[row.id],
        undo,
        split,
      };
      this.rejecting.set(false);
      this.error.set(null);
      this.apply(row.id, decided);
      if (!this.move(1, row.id) && !this.move(-1, row.id)) this.current.set(null);
      try {
        await request(row);
        this.pipeline.reload();
      } catch (error: unknown) {
        this.revert(row.id, decided);
        if (this.selected()?.rows.some((r) => r.id === row.id)) this.current.set(row.id);
        this.error.set(`${row.role}: ${problemMessage(error, this.t().problem)}`);
      }
    });
  }

  /**
   * Takes a decision of the open list back at once, and decides it again when the server refuses. Nothing happens
   * while a request on the vacancy is in flight: an undo waits until its decision is answered, and one that failed
   * leaves nothing to take back.
   */
  private takeBack(row: ReviewRow): void {
    this.write(row.id, async () => {
      const decided = this.decisions()[row.id];
      const undo = decided?.undo;
      if (!decided || !undo) return;
      this.error.set(null);
      this.current.set(row.id);
      this.focusRow(row.id);
      const done: Decided | null = decided.split
        ? {
            ...decided,
            outcome: { text: this.t().review.splitDone, tone: 'no' },
            undo: null,
            split: false,
          }
        : null;
      // Split of a merge: the row stays decided, now split, with nothing left to take back.
      if (done) this.apply(row.id, done);
      else this.revert(row.id, decided);
      try {
        await undo(row.id);
        this.pipeline.reload();
      } catch (error: unknown) {
        this.apply(row.id, decided);
        this.error.set(`${row.role}: ${problemMessage(error, this.t().problem)}`);
      }
    });
  }

  /** The undo that sets the status back. */
  private status(decision: StatusDecision): (id: string) => Promise<VacancyDetail> {
    return (id) => this.api.setStatus(id, decision);
  }

  private apply(id: string, decided: Decided): void {
    const list = this.selectedKey();
    this.taken.update((taken) => ({
      list,
      items: { ...(taken.list === list ? taken.items : {}), [id]: decided },
    }));
    this.moves.update((moves) => ({ ...moves, [id]: decided.move }));
  }

  private revert(id: string, decided: Decided): void {
    this.taken.update((taken) => {
      const { [id]: _, ...rest } = taken.items;
      return { list: taken.list, items: rest };
    });
    this.moves.update(({ [id]: _, ...rest }) =>
      decided.before ? { ...rest, [id]: decided.before } : rest,
    );
  }

  /** Moves to the next open row in the direction; `false` when there is none. */
  private move(step: 1 | -1, from = this.current()): boolean {
    const rows = this.selected()?.rows ?? [];
    let i = rows.findIndex((row) => row.id === from);
    if (i < 0) i = step === 1 ? -1 : rows.length;
    for (i += step; i >= 0 && i < rows.length; i += step) {
      if (this.open(rows[i])) {
        this.current.set(rows[i].id);
        this.focusRow(rows[i].id);
        return true;
      }
    }
    return false;
  }

  private focusRow(id: string): void {
    queueMicrotask(() => {
      const row = this.host.nativeElement.querySelector<HTMLElement>(
        `li[data-id="${CSS.escape(id)}"]`,
      );
      row?.focus({ preventScroll: true });
      row?.scrollIntoView?.({ block: 'nearest' });
    });
  }

  private nextOpenList(from: string): ReviewList | null {
    const lists = this.lists();
    const at = lists.findIndex((list) => list.key === from);
    for (let d = 1; d < lists.length; d++) {
      const list = lists[(at + d) % lists.length];
      if (this.due(list) > 0) return list;
    }
    return null;
  }

  private stepList(step: 1 | -1): void {
    const lists = this.lists();
    const at = lists.findIndex((list) => list.key === this.selected()?.key);
    const next = lists[Math.min(Math.max(at + step, 0), lists.length - 1)];
    if (next) this.selectList(next.key);
  }

  /** What the plain keys do; Enter and the list numbers depend on more than the key. */
  private readonly keyActions: ReadonlyMap<string, () => void> = new Map([
    ['j', () => void this.move(1)],
    ['k', () => void this.move(-1)],
    ['s', () => this.shortlist()],
    ['x', () => this.startReject()],
    ['w', () => this.toggleWatch()],
    ['u', () => this.undoLast()],
    ['o', () => this.openVacancy()],
    ['h', () => this.stepList(-1)],
    ['l', () => this.nextList()],
    ['r', () => this.openSimilar()],
  ]);

  protected onKey(event: KeyboardEvent): void {
    if (ignoredKey(event) || heldKey(event, MOVING_KEYS)) return;
    if (this.rejecting()) {
      // The reason picker takes the keys. An Esc typed right after x can come before the picker is drawn and
      // listens: the page closes it then, so the picker never stays open (P35).
      if (event.key === 'Escape') this.rejecting.set(false);
      return;
    }
    const action = this.keyAction(event);
    if (!action) return;
    action();
    event.preventDefault();
  }

  private keyAction(event: KeyboardEvent): (() => void) | null {
    if (event.key === 'Enter') return this.onRow(event) ? () => this.openVacancy() : null;
    // The list is one stop of Tab: on a row, the arrows move as j and k do.
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      return this.onRow(event) ? () => void this.move(event.key === 'ArrowDown' ? 1 : -1) : null;
    }
    const list = this.numberedList(event.key);
    if (list) return () => this.selectList(list.key);
    return this.keyActions.get(event.key) ?? null;
  }

  /** Enter opens the vacancy only from a row, so it still presses a focused button. */
  private onRow(event: KeyboardEvent): boolean {
    return event.target instanceof HTMLElement && event.target.matches('li[app-vacancy-row]');
  }

  /** The list a number key from 1 to 9 picks; `null` for another key or a number past the lists. */
  private numberedList(key: string): ReviewList | null {
    const n = Number(key);
    if (!Number.isInteger(n) || n < 1 || n > NUMBERED_LISTS) return null;
    return this.lists()[n - 1] ?? null;
  }

  /** `l` goes to the next list with something left once this one is cleared, else one list on. */
  private nextList(): void {
    if (this.cleared()?.next) this.goNext();
    else this.stepList(1);
  }
}

/** A list in the side panel: a band with its letter, the other lists with their icons. */
function navItem(
  list: ReviewList,
  count: number,
  marks: Readonly<Record<string, string>>,
): ListNavItem {
  switch (list.key) {
    case WATCH_LIST:
      return { id: list.key, name: list.name, rule: list.rule, icon: 'eye', count };
    case DUPLICATES_LIST:
      return { id: list.key, name: list.name, rule: list.rule, icon: 'copy', count };
    case REJECTED_LIST:
      return { id: list.key, name: list.name, rule: list.rule, icon: 'undo', count, passive: true };
    default:
      return {
        id: list.key,
        name: list.name,
        rule: list.rule,
        mark: marks[list.key] ?? list.name.charAt(0),
        tone: list.key,
        count,
      };
  }
}

/** Whether a moment comes soon enough after the press to belong to it. */
function soonAfter(first: Press | null, at: number): first is Press {
  return first !== null && at - first.at < FOLLOW_UP_MS;
}

/** Whether a press is the second of a double click or a double tap whose first is `first`. */
function follows(first: Press | null, press: Press): boolean {
  return (
    soonAfter(first, press.at) && Math.hypot(press.x - first.x, press.y - first.y) < FOLLOW_UP_PX
  );
}

/** A rejection or a return to Review keeps whether the row was on the watch list as this visit shows it. */
function keepingWatch(move: Move, row: ReviewRow): Move {
  return move.status === 'new' || move.status === 'rejected'
    ? { ...move, watched: row.watched }
    : move;
}
