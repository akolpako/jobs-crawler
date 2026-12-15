import { HttpErrorResponse } from '@angular/common/http';
import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  linkedSignal,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import { CompanyLogos } from '../api/company-logos';
import { CriteriaVersion } from '../api/criteria';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { VacancyDetail, VacancySummary } from '../api/vacancy';
import { CompareHost } from '../duplicates/compare-host';
import { Similar, siteMarks } from '../duplicates/similar';
import { AttentionItem, AttentionList } from '../digest/attention/attention';
import { EvalList, EvalRow } from '../evaluate/eval-list';
import { currentOf } from '../evaluate/list-keys';
import { phoneWidth } from '../evaluate/phone';
import { shownOnce } from '../shared/shown-once';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay } from '../review/review-view';
import { injectCompareRoute } from '../routing/compare-route';
import { openPlace, placeLink } from '../routing/place-link';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHint, KeyHints } from '../shared/key-hints/key-hints';
import { ignoredKey } from '../shared/keys';
import { heldKey, Writes } from '../shared/writes';
import { FollowUpClicks } from '../shared/follow-up-clicks';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Pager } from '../shared/pager/pager';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { PreparePane, PrepareTab } from './prepare-pane/prepare-pane';
import { CvPanel } from './cv/cv-panel';
import { CvResponse } from '../api/cv';
import {
  ALL_LISTS,
  APPLY_LIST,
  APPLY_STATUSES,
  CV_VIEW,
  ListCounts,
  PrepareListId,
  prepareList,
} from './prepare-lists';
import { I18n } from '../i18n/i18n';
import type { Catalog } from '../i18n/en';
import { reasonLabel } from '../shared/mark-words';
import { applyQuestion, outcomeText, PrepareOutcome } from './prepare-view';

/** The statuses of the agent's old preparations: their rows carry a quiet pill. */
const OLD_STATUSES: ReadonlySet<string> = new Set(['preparing', 'prepared']);

/** The key hints of a list; Closed has no Reject. */
function listKeys(w: Catalog['review']['keys'], closed: boolean): KeyHint[] {
  return [
    { keys: ['j', 'k'], label: w.move },
    ...(closed ? [] : [{ keys: ['x'], label: w.reject }]),
    { keys: ['r'], label: w.similar },
    { keys: ['o'], label: w.open },
  ];
}

/** The target of the writes on one vacancy: Mark applied and Reject, as in Review and on its own page. */
function target(id: string): string {
  return `vacancy:${id}`;
}

/** Your CV is where a missing or unreadable CV is fixed. */
const CV_QUERY = { list: CV_VIEW };

/** The decisions of this visit in the open list; leaving the list forgets them. */
interface Decisions {
  readonly list: PrepareListId | null;
  readonly items: Readonly<Record<string, PrepareOutcome>>;
}

/**
 * The Prepare stage: Your CV, To apply (shortlisted, and the old preparations of the agent with a pill of their status)
 * and, behind "Other" on a phone, those the employer closed while they waited here. The rows are Review's, with the
 * score tile; the selected one shows its CV for this vacancy and the Review pane, under its row on a phone. A missing
 * or unreadable CV is one problem row above To apply. Each vacancy is marked as applied after a question or rejected
 * without Undo. A decided row stays, dimmed, until the list is left, and `j` / `k` pass over it. The list and the
 * current row are in the query (`?list=apply&id=…`); without a list To apply opens, or Your CV when nothing waits and
 * there is no CV. The side panel, the list and the pane show together once their reads answered, so nothing moves.
 */
@Component({
  selector: 'app-prepare-page',
  imports: [
    SidePanel,
    ScreenNav,
    StageHint,
    Sheet,
    EvalList,
    AttentionList,
    LoadProblem,
    NgTemplateOutlet,
    Pager,
    EmptyState,
    KeyHints,
    PreparePane,
    CvPanel,
    Similar,
    CompareHost,
  ],
  templateUrl: './prepare-page.html',
  styleUrl: './prepare-page.css',
  host: { class: 'screen', '(document:keydown)': 'onKey($event)' },
})
export class PreparePage {
  private readonly api = inject(JobsApi);
  protected readonly logos = inject(CompanyLogos);
  private readonly router = inject(Router);
  private readonly confirmation = inject(Confirmation);
  private readonly pipeline = inject(PipelineStore);
  private readonly writes = inject(Writes);
  private readonly followUps = new FollowUpClicks();
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly compareRoute = injectCompareRoute();
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly phone = phoneWidth();

  /** From the query; the first list with rows when absent or unknown. */
  readonly list = input<string>();
  /** The current row; the first when absent or not on this page. */
  readonly id = input<string>();
  /** The other vacancy of Compare, from the query. */
  readonly compare = input<string>();
  /** The tab of the pane, from the query: `vacancy`, or the CV part when absent or unknown. */
  readonly tab = input<string>();
  protected readonly paneTab = computed((): PrepareTab =>
    this.tab() === 'vacancy' ? 'vacancy' : 'cv',
  );

  protected readonly placeLink = placeLink;

  private readonly asked = computed(() => prepareList(this.list()));
  /** Your CV is open instead of a list. */
  protected readonly cvShown = computed(() => this.list() === CV_VIEW);
  /** The CV of the user, for its item in the side panel and its view. */
  protected readonly cvRead = this.api.cv();
  protected readonly cvResponse = computed(() =>
    this.cvRead.hasValue() ? this.cvRead.value() : null,
  );
  protected readonly cvLoadError = computed(() => {
    const error = this.cvRead.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  /** `none` without a CV, `unread` for one without text, `ok`; `null` while it is read or when the read failed. */
  protected readonly cvState = computed((): 'none' | 'unread' | 'ok' | null => {
    const read = this.cvResponse();
    if (read === null) return null;
    if (read.cv === null) return 'none';
    const unread = read.cv.findings.some(
      (finding) => finding.key === 'extraction' && finding.level === 'none',
    );
    return unread ? 'unread' : 'ok';
  });
  /** No CV, or one without text: one row above To apply with the way to Your CV. */
  protected readonly cvProblem = computed((): AttentionItem | null => {
    if (this.open()?.id !== 'apply') return null;
    const t = this.t();
    switch (this.cvState()) {
      case 'none':
        return {
          status: 'idle',
          label: t.prepare.noCvLabel,
          text: t.prepare.noCv,
          fix: t.cv.add,
          link: '/prepare',
          queryParams: CV_QUERY,
        };
      case 'unread':
        return {
          status: 'fail',
          label: t.cv.findings.notRead,
          text: t.prepare.noText,
          fix: t.prepare.uploadText,
          link: '/prepare',
          queryParams: CV_QUERY,
        };
      default:
        return null;
    }
  });
  /** The page of the pager in the open list; another list starts on its first. */
  protected readonly page = linkedSignal({ source: this.asked, computation: () => 0 });
  private readonly reads = {
    apply: this.api.vacancies(() => ({
      status: [...APPLY_STATUSES],
      source: '',
      q: '',
      page: this.asked()?.id === 'apply' ? this.page() : 0,
    })),
    closed: this.api.closedVacancies(() => (this.asked()?.id === 'closed' ? this.page() : 0)),
  };

  private readonly decisions = signal<Decisions>({ list: null, items: {} });
  protected readonly rejecting = signal(false);
  protected readonly error = signal<string | null>(null);
  /** The row Compare was opened from, kept while it is open. */
  protected readonly compareBase = signal<string | null>(null);

  /** The open list; `null` while Your CV is open or the lists are counted to find the first with rows. */
  protected readonly open = computed(() =>
    this.cvShown() ? null : (this.asked() ?? (this.totals().apply === null ? null : APPLY_LIST)),
  );
  /**
   * What opens without a view in the address: To apply, or Your CV when nothing waits and there is no CV; `null` until
   * both are known. A CV that cannot be read leaves To apply.
   */
  private readonly firstView = computed(() => {
    const waiting = this.totals().apply;
    if (waiting === null) return null;
    if (waiting > 0 || this.cvRead.error()) return APPLY_LIST.id;
    const read = this.cvResponse();
    if (read === null) return null;
    return read.cv === null ? CV_VIEW : APPLY_LIST.id;
  });
  private readonly decided = computed(() => {
    const decisions = this.decisions();
    return decisions.list === this.open()?.id ? decisions.items : {};
  });

  /** What the server holds in each list. */
  private readonly totals = computed<ListCounts>(() => ({
    apply: this.total('apply'),
    closed: this.total('closed'),
  }));
  /** What is left to do in each list: the open one without its rows decided in this visit. */
  protected readonly counts = computed<ListCounts>(() => {
    const totals = this.totals();
    const open = this.open()?.id;
    const decided = Object.keys(this.decided()).length;
    return Object.fromEntries(
      ALL_LISTS.map((list) => {
        const total = totals[list.id];
        return [list.id, total !== null && list.id === open ? total - decided : total];
      }),
    ) as Record<PrepareListId, number | null>;
  });

  private readonly openRead = computed(() => {
    const list = this.open();
    return list ? this.reads[list.id] : null;
  });
  protected readonly result = computed(() => {
    const read = this.openRead();
    return read?.hasValue() ? read.value() : null;
  });
  protected readonly loadError = computed(() => {
    const error = this.openRead()?.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected readonly entries = computed<(ScreenNavItem | ScreenNavLabel)[]>(() => {
    const w = this.t().prepare;
    return [this.cvEntry(), ...this.listEntries(w)];
  });

  /** Your CV; a missing one is the problem row above To apply, not a violet button here. */
  private cvEntry(): ScreenNavItem {
    return { id: CV_VIEW, name: this.t().cv.view, count: null };
  }

  /** The lists with what is left in each, a zero not printed; Other heads only the menu of a phone. */
  private listEntries(w: Catalog['prepare']): (ScreenNavItem | ScreenNavLabel)[] {
    return ALL_LISTS.flatMap((list) => [
      ...(list.other ? [{ label: w.other, menuOnly: true }] : []),
      { id: list.id, name: w.lists[list.id].name, count: this.counts()[list.id] || null },
    ]);
  }
  protected readonly rows = computed<EvalRow[]>(() => {
    const closed = this.open()?.id === 'closed';
    return (this.result()?.items ?? []).map((vacancy) => this.row(vacancy, closed));
  });
  private readonly ids = computed(() => this.rows().map((row) => row.key));
  protected readonly current = computed(() => currentOf(this.ids(), this.id() ?? null));
  /** The outcome of the current row in this visit; `null` while it waits. */
  protected readonly outcome = computed(() => {
    const id = this.current();
    return id === null ? null : (this.decided()[id] ?? null);
  });
  /** The empty To apply leads to Review; Closed leads nowhere. */
  protected readonly goLabel = computed(() =>
    this.open()?.other ? undefined : this.t().prepare.goToReview,
  );
  protected readonly keys = computed(() =>
    listKeys(this.t().review.keys, this.open()?.id === 'closed'),
  );

  /** Nothing to show beside the list: an empty list or one that did not load takes the width. */
  protected readonly paneless = computed(
    () => this.loadError() !== null || (this.result() !== null && this.rows().length === 0),
  );

  protected readonly detail = this.api.vacancy(this.current);
  /** The CV for the current vacancy while its tab shows, read here so the page shows it together with the rest. */
  private readonly fitVacancy = computed(() =>
    !this.cvShown() &&
    this.cvState() === 'ok' &&
    this.open()?.id !== 'closed' &&
    this.paneTab() === 'cv'
      ? this.current()
      : null,
  );
  protected readonly fitRead = this.api.cvFit(this.fitVacancy);
  private readonly loaded = computed(() => (this.detail.hasValue() ? this.detail.value() : null));
  /** The vacancy of the current row; the pane waits while another one is read. */
  protected readonly vacancy = computed(() => {
    const vacancy = this.loaded();
    return vacancy?.id === this.current() ? vacancy : null;
  });
  /**
   * Mark applied is asked or in flight on the shown vacancy, or its rejection is: neither takes a press, since the
   * second would be refused over the first.
   */
  protected readonly busy = computed(() => {
    const id = this.vacancy()?.id;
    return id !== undefined && this.writes.has(target(id));
  });
  private readonly companyRead = this.api.company(() => this.vacancy()?.companyId ?? null);
  protected readonly company = computed(() =>
    this.companyRead.hasValue() ? this.companyRead.value() : null,
  );
  protected readonly companyFailed = failedReads(
    () => this.t().problem,
    () => [this.companyRead],
  );
  private readonly versions = this.api.criteriaVersions();
  protected readonly version = computed(
    (): CriteriaVersion | null =>
      readList(this.versions).find(
        (version) => version.version === this.vacancy()?.criteriaVersion,
      ) ?? null,
  );
  private readonly sources = this.api.sources();
  private readonly sourceList = computed(() => readList(this.sources));
  protected readonly sourceNames = computed(() =>
    Object.fromEntries(this.sourceList().map((s) => [s.id, s.badge?.name ?? s.id])),
  );
  protected readonly sites = computed(() => siteMarks(this.sourceList()));
  /** Loaded once per visit, so the numbers of the reasons stay put. */
  private readonly rejectReasons = this.api.rejectReasons();
  protected readonly reasons = computed(() => readList(this.rejectReasons));
  /** The group of the current row, for "N similar ▾". */
  protected readonly related = this.api.related(this.current);
  protected readonly group = computed(() =>
    this.related.hasValue() ? this.related.value() : null,
  );
  private readonly similar = viewChild(Similar);

  /** One line above the list for all that failed; the CV counts above To apply only, which needs it. */
  protected readonly failed = failedReads(
    () => this.t().problem,
    () => {
      const list = this.openRead();
      return [
        ...(list ? [list] : []),
        this.sources,
        this.versions,
        this.rejectReasons,
        ...(this.open()?.id === 'apply' ? [this.cvRead] : []),
      ];
    },
  );
  /** The selected vacancy has a problem line of its own, in the pane. */
  protected readonly detailFailed = failedReads(
    () => this.t().problem,
    () => [this.detail],
  );

  /**
   * The side panel, the list and, beside it or under its first row, the pane with its company and similar postings
   * come together once their reads answered, so nothing moves on the page; a later read shows in its own place.
   */
  protected readonly ready = shownOnce(
    () =>
      Object.values(this.reads).every((read) => read.hasValue() || read.error() !== undefined) &&
      (this.cvRead.error() !== undefined || this.cvResponse() !== null) &&
      (this.cvShown() || this.listAnswered()),
  );

  private listAnswered(): boolean {
    const read = this.openRead();
    if (!read) return false;
    if (read.error()) return true;
    if (!read.hasValue()) return false;
    return this.current() === null || this.paneAnswered();
  }

  private paneAnswered(): boolean {
    if (this.detail.error()) return true;
    if (this.vacancy() === null) return false;
    if (this.vacancy()?.companyId && this.companyRead.isLoading()) return false;
    if (this.related.isLoading()) return false;
    return (
      this.fitVacancy() === null || this.fitRead.hasValue() || this.fitRead.error() !== undefined
    );
  }

  constructor() {
    // Without a list in the address, the first list with rows goes into it once all are counted, so picking a row
    // keeps it and the pager has a list to page.
    effect(() => {
      const first = this.asked() || this.cvShown() ? null : this.firstView();
      if (first) {
        void this.router.navigate(['/prepare'], {
          queryParams: { list: first },
          queryParamsHandling: 'merge',
          replaceUrl: true,
        });
      }
    });
    // Leaving a list forgets its decisions and closes the reason picker; its rows are read again.
    let shown: PrepareListId | null = null;
    effect(() => {
      const list = this.open()?.id ?? null;
      if (list === shown) return;
      const left = shown;
      shown = list;
      untracked(() => {
        const decided = Object.keys(this.decisions().items).length > 0;
        this.decisions.set({ list, items: {} });
        this.rejecting.set(false);
        this.error.set(null);
        if (left && decided) this.reads[left].reload();
      });
    });
  }

  /** An upload answers with the CV as stored: the side panel and the view take it without another read. */
  protected cvStored(response: CvResponse): void {
    this.cvRead.set(response);
  }

  protected cvReload(): void {
    this.cvRead.reload();
  }

  protected pickList(id: string): void {
    void this.router.navigate(['/prepare'], { queryParams: { list: id } });
  }

  /** Makes a row current; the history keeps one entry per list, not per row. */
  protected select(id: string): void {
    this.rejecting.set(false);
    void this.router.navigate(['/prepare'], {
      queryParams: { list: this.open()?.id ?? null, id, tab: this.tabParam() },
      replaceUrl: true,
    });
  }

  /** Keeps the tab in the address; the CV tab is the address without one. */
  protected pickTab(tab: PrepareTab): void {
    void this.router.navigate(['/prepare'], {
      queryParams: { tab: tab === 'cv' ? null : tab },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  private tabParam(): string | null {
    return this.paneTab() === 'cv' ? null : this.paneTab();
  }

  protected openVacancy(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected goOn(): void {
    void this.router.navigate(['/review']);
  }

  protected openPlace(placeId: string): void {
    openPlace(this.router, placeId);
  }

  protected compareWith(otherId: string): void {
    this.compareBase.set(this.current());
    this.compareRoute.open(otherId);
  }

  protected closeCompare(): void {
    if (this.compare()) this.compareRoute.close();
  }

  /** After Compare merged, split or kept apart, the group is read again. */
  protected reloadAfterCompare(): void {
    this.related.reload();
  }

  /** Mark applied on any vacancy of To apply: asks first, since it cannot be taken back. */
  protected markApplied(): Promise<void> {
    const vacancy = this.waiting();
    if (!vacancy || this.open()?.id !== 'apply') return Promise.resolve();
    return this.write(vacancy, async () => {
      if (!(await this.confirmation.ask(applyQuestion(this.t(), vacancy)))) return;
      this.followUps.started();
      await this.decide(vacancy, { status: 'applied' }, { kind: 'applied' });
    });
  }

  protected startReject(): void {
    if (this.waiting() && !this.busy() && this.open()?.id !== 'closed') this.rejecting.set(true);
  }

  protected reject(reason: string): void {
    const vacancy = this.waiting();
    if (!vacancy) return;
    const found = this.reasons().find((r) => r.key === reason);
    const label = found ? reasonLabel(this.t().shared.marks, found) : reason;
    this.rejecting.set(false);
    void this.write(vacancy, () =>
      this.decide(
        vacancy,
        { status: 'rejected', reason },
        { kind: 'rejected', label, started: vacancy.preparation !== null },
      ),
    );
  }

  /** Runs a decision on the vacancy unless one runs on it already. */
  private write(vacancy: VacancyDetail, action: () => Promise<void>): Promise<void> {
    return this.writes.run(target(vacancy.id), () => {
      this.followUps.started();
      return action();
    });
  }

  protected onKey(event: KeyboardEvent): void {
    if (ignoredKey(event) || heldKey(event)) return;
    if (this.rejecting()) {
      // The reason picker takes the keys; an Esc typed before it listens still closes it.
      if (event.key === 'Escape') this.rejecting.set(false);
      return;
    }
    const action = this.keyAction(event.key);
    if (!action) return;
    event.preventDefault();
    action();
  }

  private keyAction(key: string): (() => void) | null {
    const current = this.current();
    if (current === null) return null;
    switch (key) {
      case 'j':
        return () => this.move(1);
      case 'k':
        return () => this.move(-1);
      case 'x':
        return () => this.startReject();
      case 'r':
        return () => void this.similar()?.open();
      case 'o':
        return () => this.openVacancy(current);
      default:
        return null;
    }
  }

  /** The vacancy of the current row while it waits for a decision; `null` once decided or while it is read. */
  private waiting(): VacancyDetail | null {
    const vacancy = this.vacancy();
    return vacancy && !(vacancy.id in this.decided()) ? vacancy : null;
  }

  /**
   * Sends the decision and marks the row once the server took it. A refusal is shown with the vacancy's role; on 409
   * the vacancy changed elsewhere, so it and its list are read again.
   */
  private async decide(
    vacancy: VacancyDetail,
    decision: Parameters<JobsApi['setStatus']>[1],
    outcome: PrepareOutcome,
  ): Promise<void> {
    const list = this.open()?.id ?? null;
    this.error.set(null);
    try {
      await this.api.setStatus(vacancy.id, decision);
    } catch (error) {
      this.error.set(`${vacancy.role}: ${problemMessage(error, this.t().problem)}`);
      if (error instanceof HttpErrorResponse && error.status === 409) this.readAgain();
      return;
    }
    if (this.decisions().list !== list) return;
    this.decisions.update((decisions) => ({
      list,
      items: { ...decisions.items, [vacancy.id]: outcome },
    }));
    this.pipeline.reload();
  }

  /** The status of the vacancy changed elsewhere: the refusal stays on the page while the list drops the row. */
  protected adviceRefused(vacancy: VacancyDetail, message: string): void {
    this.error.set(`${vacancy.role}: ${message}`);
    this.readAgain();
  }

  /** The vacancy changed elsewhere or a read failed: reads it, the open list and a CV that failed again. */
  protected readAgain(): void {
    this.detail.reload();
    this.openRead()?.reload();
    if (this.cvRead.error()) this.cvReload();
  }

  /** Moves to the next row in the direction that waits for a decision; stays at the ends. */
  private move(step: 1 | -1): void {
    const ids = this.ids();
    const decided = this.decided();
    let at = ids.indexOf(this.current() ?? '');
    for (at += step; at >= 0 && at < ids.length; at += step) {
      if (!(ids[at] in decided)) {
        this.select(ids[at]);
        this.focusRow(at);
        return;
      }
    }
  }

  private focusRow(at: number): void {
    queueMicrotask(() =>
      this.host.nativeElement
        .querySelectorAll<HTMLElement>('app-eval-list .row')
        [at]?.focus({ preventScroll: true }),
    );
  }

  /** Review's row: the score tile, the role, company, place, the day it was posted or closed, and the counts. */
  private row(vacancy: VacancySummary, closed: boolean): EvalRow {
    const w = this.t().prepare;
    const f = this.i18n.formats();
    const outcome = this.decided()[vacancy.id];
    return {
      key: vacancy.id,
      role: vacancy.role,
      company: vacancy.company,
      logo: this.logos.logo(vacancy.companyId),
      location: vacancy,
      date:
        closed && vacancy.closedAt
          ? w.closedOn(shortDay(f, vacancy.closedAt))
          : shortDay(f, vacancy.postedAt),
      pills: OLD_STATUSES.has(vacancy.status)
        ? [{ text: w.was[vacancy.status], tone: 'neutral', hint: w.wasTip[vacancy.status] }]
        : [],
      ...this.rating(vacancy, closed),
      ...(outcome ? { outcome: outcomeText(w, outcome) } : {}),
    };
  }

  /** The score tile and the counts of a rated row. */
  private rating(vacancy: VacancySummary, closed: boolean): Pick<EvalRow, 'score' | 'counts'> {
    const { score, group, plus, minus, marks } = vacancy;
    if (score === null || !group) return {};
    return {
      score: { value: score, band: group, breakdown: this.scoreTip(vacancy, closed) },
      counts: { plus, minus, marks },
    };
  }

  /** When it was shortlisted or closed, then what the score is summed from, as in the bubble of the pane. */
  private scoreTip(vacancy: VacancySummary, closed: boolean): string | null {
    const w = this.t().prepare.pane;
    const at = closed ? vacancy.closedAt : vacancy.shortlistedAt;
    const day = at ? shortDay(this.i18n.formats(), at) : null;
    const when = day ? (closed ? w.closedOn(day) : w.shortlistedOn(day)) : null;
    return [when, vacancy.breakdown].filter((part) => !!part).join(' ') || null;
  }

  private total(id: PrepareListId): number | null {
    const read = this.reads[id];
    return read.hasValue() ? read.value().total : null;
  }
}
