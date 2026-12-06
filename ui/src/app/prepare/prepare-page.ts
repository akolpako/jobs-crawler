import { HttpErrorResponse } from '@angular/common/http';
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
import { VacancyDetail, VacancySummary } from '../api/vacancy';
import { CompareHost } from '../duplicates/compare-host';
import { Similar, siteMarks } from '../duplicates/similar';
import { currentOf } from '../evaluate/list-keys';
import { PipelineStore } from '../pipeline/pipeline-store';
import { shortDay } from '../review/review-view';
import { injectCompareRoute } from '../routing/compare-route';
import { openPlace, placeLink } from '../routing/place-link';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { KeyHint, KeyHints } from '../shared/key-hints/key-hints';
import { ignoredKey } from '../shared/keys';
import { Pager } from '../shared/pager/pager';
import { PickItem, PickList } from '../shared/pick-list/pick-list';
import { ScreenNav, ScreenNavItem, ScreenNavLabel } from '../shared/screen-nav/screen-nav';
import { Sheet } from '../shared/sheet/sheet';
import { SidePanel } from '../shared/side-panel/side-panel';
import { StageHint } from '../shared/stage-hint/stage-hint';
import { PreparePane } from './prepare-pane/prepare-pane';
import { CvPanel } from './cv/cv-panel';
import { CvResponse } from '../api/cv';
import {
  ALL_LISTS,
  CV_VIEW,
  firstList,
  PREPARE_LISTS,
  ListCounts,
  nextList,
  PrepareListId,
  prepareList,
} from './prepare-lists';
import { I18n } from '../i18n/i18n';
import type { Catalog } from '../i18n/en';
import { reasonLabel } from '../shared/mark-words';
import { applyQuestion, outcomeText, preparationFiles, PrepareOutcome } from './prepare-view';

/** The key hints of a list; Closed has no Reject. */
function listKeys(w: Catalog['review']['keys'], closed: boolean): KeyHint[] {
  return [
    { keys: ['j', 'k'], label: w.move },
    ...(closed ? [] : [{ keys: ['x'], label: w.reject }]),
    { keys: ['r'], label: w.similar },
    { keys: ['o'], label: w.open },
  ];
}

/** The decisions of this visit in the open list; leaving the list forgets them. */
interface Decisions {
  readonly list: PrepareListId | null;
  readonly items: Readonly<Record<string, PrepareOutcome>>;
}

/**
 * The Prepare stage: the vacancies shortlisted, in work and ready to apply, one list per status, and under "Other" those
 * the employer closed while they were prepared. The selected one shows its application, its files and the Review pane;
 * a ready one is marked as applied after a question, any of the three is rejected without Undo. A decided row stays,
 * dimmed, until the list is left, and `j` / `k` pass over it. The list and the current row are in the query
 * (`?list=todo&id=…`); without a list the first of the three with rows opens.
 */
@Component({
  selector: 'app-prepare-page',
  imports: [
    SidePanel,
    ScreenNav,
    StageHint,
    Sheet,
    PickList,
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
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly compareRoute = injectCompareRoute();
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  /** From the query; the first list with rows when absent or unknown. */
  readonly list = input<string>();
  /** The current row; the first when absent or not on this page. */
  readonly id = input<string>();
  /** The other vacancy of Compare, from the query. */
  readonly compare = input<string>();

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
  /** The page of the pager in the open list; another list starts on its first. */
  protected readonly page = linkedSignal({ source: this.asked, computation: () => 0 });
  private readonly reads = {
    ready: this.read('ready'),
    work: this.read('work'),
    todo: this.read('todo'),
    closed: this.api.closedVacancies(() => (this.asked()?.id === 'closed' ? this.page() : 0)),
  };

  private readonly decisions = signal<Decisions>({ list: null, items: {} });
  protected readonly rejecting = signal(false);
  protected readonly error = signal<string | null>(null);
  /** The row Compare was opened from, kept while it is open. */
  protected readonly compareBase = signal<string | null>(null);

  /** The open list; `null` while Your CV is open or the lists are counted to find the first with rows. */
  protected readonly open = computed(() =>
    this.cvShown() ? null : (this.asked() ?? firstList(this.totals())),
  );
  /**
   * What opens without a view in the address: the first list with rows, or Your CV when nothing waits and there is
   * no CV; `null` until both are known. A CV that cannot be read leaves the lists.
   */
  private readonly firstView = computed(() => {
    const first = firstList(this.totals());
    if (!first) return null;
    const nothing = PREPARE_LISTS.every((list) => this.totals()[list.id] === 0);
    if (!nothing || this.cvRead.error()) return first.id;
    const read = this.cvResponse();
    if (read === null) return null;
    return read.cv === null ? CV_VIEW : first.id;
  });
  private readonly decided = computed(() => {
    const decisions = this.decisions();
    return decisions.list === this.open()?.id ? decisions.items : {};
  });

  /** What the server holds in each list. */
  private readonly totals = computed<ListCounts>(() => ({
    ready: this.total('ready'),
    work: this.total('work'),
    todo: this.total('todo'),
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
  protected readonly loading = computed(() => this.openRead()?.isLoading() ?? true);
  protected readonly loadError = computed(() => {
    const error = this.openRead()?.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  protected readonly entries = computed<(ScreenNavItem | ScreenNavLabel)[]>(() => {
    const w = this.t().prepare;
    return [this.cvEntry(), ...this.listEntries(w)];
  });

  /** Your CV with the name of its file, or the violet Add CV while there is none. */
  private cvEntry(): ScreenNavItem {
    const w = this.t().cv;
    const read = this.cvResponse();
    const cv = read?.cv ?? null;
    const missing = read !== null && cv === null;
    return {
      id: CV_VIEW,
      name: missing ? w.add : w.view,
      short: missing ? w.add : w.short,
      count: null,
      ...(cv ? { note: cv.fileName } : {}),
      ...(missing ? { want: true } : {}),
    };
  }

  private listEntries(w: Catalog['prepare']): (ScreenNavItem | ScreenNavLabel)[] {
    return ALL_LISTS.flatMap((list) => [
      ...(list.other ? [{ label: w.other }] : []),
      {
        id: list.id,
        name: w.lists[list.id].name,
        short: w.lists[list.id].short,
        count: this.counts()[list.id],
      },
    ]);
  }
  protected readonly rows = computed<PickItem[]>(() => {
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
  /** Where the empty state of the open list leads: another of the three lists with rows; Closed leads nowhere. */
  protected readonly next = computed(() => {
    const list = this.open();
    return list ? nextList(list, this.counts()) : null;
  });

  /** `Go to In work (1)`, or `Go to Review` when no list has rows; none in Closed. */
  protected readonly goLabel = computed(() => {
    if (this.open()?.other) return undefined;
    const next = this.next();
    const w = this.t().prepare;
    return next ? w.goTo(w.lists[next.id].name, this.counts()[next.id]) : w.goToReview;
  });
  protected readonly keys = computed(() =>
    listKeys(this.t().review.keys, this.open()?.id === 'closed'),
  );

  protected readonly detail = this.api.vacancy(this.current);
  private readonly loaded = computed(() => (this.detail.hasValue() ? this.detail.value() : null));
  /** The vacancy of the current row; the pane waits while another one is read. */
  protected readonly vacancy = computed(() => {
    const vacancy = this.loaded();
    return vacancy?.id === this.current() ? vacancy : null;
  });
  private readonly companyRead = this.api.company(() => this.vacancy()?.companyId ?? null);
  protected readonly company = computed(() =>
    this.companyRead.hasValue() ? this.companyRead.value() : null,
  );
  private readonly versions = this.api.criteriaVersions();
  protected readonly version = computed(
    (): CriteriaVersion | null =>
      this.versions
        .value()
        .find((version) => version.version === this.vacancy()?.criteriaVersion) ?? null,
  );
  private readonly sources = this.api.sources();
  protected readonly sourceNames = computed(() =>
    Object.fromEntries(this.sources.value().map((s) => [s.id, s.badge?.name ?? s.id])),
  );
  protected readonly sites = computed(() => siteMarks(this.sources.value()));
  /** Loaded once per visit, so the numbers of the reasons stay put. */
  private readonly rejectReasons = this.api.rejectReasons();
  protected readonly reasons = computed(() => this.rejectReasons.value());
  /** The group of the current row, for "N similar ▾". */
  protected readonly related = this.api.related(this.current);
  protected readonly group = computed(() =>
    this.related.hasValue() ? this.related.value() : null,
  );
  private readonly similar = viewChild(Similar);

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
      queryParams: { list: this.open()?.id ?? null, id },
      replaceUrl: true,
    });
  }

  protected openVacancy(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected goOn(): void {
    const next = this.next();
    if (next) this.pickList(next.id);
    else void this.router.navigate(['/review']);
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

  /** Mark applied on a ready vacancy: asks first, since it cannot be taken back. */
  protected async markApplied(): Promise<void> {
    const vacancy = this.waiting();
    if (!vacancy || this.open()?.id !== 'ready') return;
    if (!(await this.confirmation.ask(applyQuestion(this.t(), vacancy)))) return;
    const files = preparationFiles(this.t().vacancy, vacancy).length;
    this.decide(vacancy, { status: 'applied' }, { kind: 'applied', files });
  }

  protected startReject(): void {
    if (this.waiting() && this.open()?.id !== 'closed') this.rejecting.set(true);
  }

  protected reject(reason: string): void {
    const vacancy = this.waiting();
    if (!vacancy) return;
    const found = this.reasons().find((r) => r.key === reason);
    const label = found ? reasonLabel(this.t().shared.marks, found) : reason;
    this.rejecting.set(false);
    this.decide(
      vacancy,
      { status: 'rejected', reason },
      { kind: 'rejected', label, started: vacancy.preparation !== null },
    );
  }

  protected onKey(event: KeyboardEvent): void {
    if (ignoredKey(event)) return;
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
  private decide(
    vacancy: VacancyDetail,
    decision: Parameters<JobsApi['setStatus']>[1],
    outcome: PrepareOutcome,
  ): void {
    const list = this.open()?.id ?? null;
    this.error.set(null);
    this.api.setStatus(vacancy.id, decision).then(
      () => {
        if (this.decisions().list !== list) return;
        this.decisions.update((decisions) => ({
          list,
          items: { ...decisions.items, [vacancy.id]: outcome },
        }));
        this.pipeline.reload();
      },
      (error: unknown) => {
        this.error.set(`${vacancy.role}: ${problemMessage(error, this.t().problem)}`);
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.detail.reload();
          this.openRead()?.reload();
        }
      },
    );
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
        .querySelectorAll<HTMLElement>('app-pick-list .pick')
        [at]?.focus({ preventScroll: true }),
    );
  }

  private row(vacancy: VacancySummary, closed: boolean): PickItem {
    const w = this.t().prepare;
    const posted = shortDay(this.i18n.formats(), vacancy.postedAt);
    const outcome = this.decided()[vacancy.id];
    return {
      key: vacancy.id,
      role: vacancy.role,
      company: vacancy.company,
      logo: this.logos.logo(vacancy.companyId),
      location: vacancy,
      date:
        closed && vacancy.closedAt
          ? w.closedOn(shortDay(this.i18n.formats(), vacancy.closedAt))
          : posted,
      ...(closed && posted ? { dateHint: w.postedOn(posted) } : {}),
      ...(vacancy.score !== null && vacancy.group
        ? { score: { value: vacancy.score, band: vacancy.group, breakdown: vacancy.breakdown } }
        : {}),
      ...(outcome
        ? {
            outcome: {
              text: outcomeText(w, outcome),
              tone: outcome.kind === 'applied' ? 'ok' : 'no',
            },
          }
        : {}),
    };
  }

  /**
   * The vacancies of one status: the list in the address on the page of the pager, the others on their first page.
   * The request follows the page number alone, so opening a list or picking a row does not read the lists again.
   */
  private read(id: Exclude<PrepareListId, 'closed'>) {
    const list = prepareList(id)!;
    const page = computed(() => (this.asked()?.id === id ? this.page() : 0));
    return this.api.vacancies(() => ({ status: [list.status], source: '', q: '', page: page() }));
  }

  private total(id: PrepareListId): number | null {
    const read = this.reads[id];
    return read.hasValue() ? read.value().total : null;
  }
}
