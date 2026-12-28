import { CompanyLogos } from '../api/company-logos';
import {
  Component,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  signal,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { form, FormField, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { briefsLackWebSearch } from '../api/briefs-off';
import { keyLabel } from '../shared/key-label';
import { DuplicateLink, StatusDecision, VacancyDetail } from '../api/vacancy';
import { WATCH_LIST } from '../api/review';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CompareHost } from '../duplicates/compare-host';
import {
  decidedBy,
  decisionDay,
  decisionNote,
  decisionSentence,
  verdictPill,
} from '../duplicates/duplicate-words';
import { Similar, siteMarks } from '../duplicates/similar';
import { injectCompareRoute } from '../routing/compare-route';
import { injectBackLink } from '../routing/back-link';
import { ignoredKey } from '../shared/keys';
import { heldKey, WriteControl, Writes } from '../shared/writes';
import { FollowUpClicks } from '../shared/follow-up-clicks';
import { Confirmation } from '../shared/confirm/confirmation';
import { applyQuestion } from '../prepare/prepare-view';
import { reviewsText } from '../review/vacancy-preview/vacancy-preview';
import { shortDay, vacancyFacts } from '../review/review-view';
import { CompanyAvatar } from '../shared/company-avatar/company-avatar';
import { CompanyCard } from '../shared/company-card/company-card';
import { FactGrid } from '../shared/fact-grid/fact-grid';
import { Files } from '../shared/files/files';
import { Pill } from '../shared/pill/pill';
import { PlaceName } from '../shared/place/place';
import { openPlace, placeLink } from '../routing/place-link';
import { Quote } from '../shared/quote/quote';
import { ReasonPicker } from '../shared/reason-picker/reason-picker';
import { RedFlag } from '../shared/red-flag/red-flag';
import { RatingWhy } from '../shared/rating-why/rating-why';
import { Sheet } from '../shared/sheet/sheet';
import {
  filteredByCard,
  filterQuotes,
  quoteCite,
  rulesBadge,
  statusPill,
} from '../shared/status-words';
import { Timeline } from '../shared/timeline/timeline';
import { MinusMark, minusMarks, VacancyText } from '../shared/vacancy-text/vacancy-text';
import {
  duplicateNote,
  fileKind,
  historyEvents,
  ratingBreakdown,
  ratingChips,
  recentRedFlags,
  statusActions,
} from './vacancy-view';
import { I18n } from '../i18n/i18n';
import { reasonLabel } from '../shared/mark-words';

interface Message {
  readonly kind: 'ok' | 'error';
  readonly text: string;
}

/** The target of the writes on one vacancy: every decision on it, as in Review and Prepare. */
function target(id: string): string {
  return `vacancy:${id}`;
}

/** What a decision says after it: fixed, or by the vacancy the server answers with. */
type DoneText = string | ((after: VacancyDetail) => string);

/**
 * One vacancy with everything stored about it: text, its score and why, the filter quote, the company's red
 * flags and brief, the user's notes and the history. The user changes its status and adds notes here.
 */
@Component({
  selector: 'app-vacancy-page',
  imports: [
    LoadProblem,
    Sheet,
    RouterLink,
    FormField,
    CompanyAvatar,
    Pill,
    FactGrid,
    Quote,
    RedFlag,
    CompanyCard,
    VacancyText,
    Timeline,
    Files,
    ReasonPicker,
    RatingWhy,
    PlaceName,
    Similar,
    CompareHost,
    WriteControl,
  ],
  templateUrl: './vacancy-page.html',
  styleUrl: './vacancy-page.css',
  host: { class: 'screen no-side', '(document:keydown)': 'onKey($event)' },
})
export class VacancyPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly logos = inject(CompanyLogos);
  private readonly pipeline = inject(PipelineStore);
  private readonly router = inject(Router);
  private readonly confirmation = inject(Confirmation);
  private readonly writes = inject(Writes);
  private readonly followUps = new FollowUpClicks();
  private readonly compareRoute = injectCompareRoute();
  /** The list the app came from; Review without one. */
  protected readonly back = injectBackLink();

  /** From the route. */
  readonly id = input.required<string>();
  /** The other vacancy of Compare, from the query. */
  readonly compare = input<string>();

  protected readonly vacancy = this.api.vacancy(() => this.id());
  private readonly loaded = computed(() => (this.vacancy.hasValue() ? this.vacancy.value() : null));
  protected readonly company = this.api.company(() => this.loaded()?.companyId ?? null);
  /** A failed company read is said where its card would be. */
  protected readonly companyFailed = failedReads(
    () => this.t().problem,
    () => [this.company],
  );
  protected readonly related = this.api.related(() => this.id());
  private readonly evaluations = this.api.builtInRuns(
    () => this.companyData()?.shortBrief === null,
  );
  /** Why a company has no brief; `null` when nothing stopped one, or the runs cannot be read. */
  protected readonly briefMissing = computed(() =>
    this.evaluations.hasValue() && briefsLackWebSearch(this.evaluations.value().items)
      ? this.t().shared.companyCard.noWebSearch
      : null,
  );
  /** The company as the page draws it: one without a brief waits for the reason, so that no text changes once drawn. */
  protected readonly companyShown = computed(() => {
    const company = this.companyData();
    const read = this.evaluations.hasValue() || this.evaluations.error() !== undefined;
    return company?.shortBrief === null && !read ? null : company;
  });
  /** The vacancy this one is merged into; `null` unless it is merged. */
  private readonly primary = this.api.vacancy(() => this.loaded()?.mergedInto ?? null);
  private readonly duplicateLog = this.api.duplicateDecisions(() => ({ vacancyId: this.id() }));
  /** The entries as read; none while they load or failed to load. */
  private readonly duplicateLogEntries = computed(() =>
    this.duplicateLog.hasValue() ? this.duplicateLog.value() : [],
  );
  private readonly similar = viewChild(Similar);
  private readonly versions = this.api.criteriaVersions();
  private readonly rejectReasons = this.api.rejectReasons();
  private readonly sources = this.api.sources();

  protected readonly rejecting = signal(false);
  /**
   * A decision on the vacancy is asked or in flight: all its decisions take no press, since one would undo or refuse
   * the other.
   */
  protected readonly busy = computed(() => this.writes.has(target(this.id())));
  /** What the last action came to; another vacancy starts without one. */
  protected readonly message = linkedSignal<string, Message | null>({
    source: this.id,
    computation: () => null,
  });
  protected readonly note = signal({ text: '' });
  protected readonly noteForm = form(this.note);

  protected readonly reasons = computed(() => readList(this.rejectReasons));
  private readonly sourceList = computed(() => readList(this.sources));
  protected readonly status = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? statusPill(this.i18n.t().shared, vacancy.status) : null;
  });
  protected readonly actions = computed(() => {
    const vacancy = this.loaded();
    return statusActions(vacancy?.status ?? '', !!vacancy?.preparation);
  });
  private readonly sourceName = computed(() => {
    const names = new Map(this.sourceList().map((s) => [s.id, s.badge?.name ?? s.id]));
    return (id: string) => names.get(id) ?? id;
  });
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');
  protected readonly placeLink = placeLink;
  protected readonly facts = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy) return [];
    return vacancyFacts(
      { t: this.t(), f: this.i18n.formats() },
      vacancy,
      this.sourceName(),
      this.placeFact(),
    );
  });
  private readonly version = computed(() => {
    const number = this.loaded()?.criteriaVersion;
    return readList(this.versions).find((version) => version.version === number) ?? null;
  });
  /** The company's red flags of the last 12 months, for the warning under the vacancy. */
  private readonly redFlags = computed(() =>
    recentRedFlags(this.company.hasValue() ? this.company.value().redFlags : [], new Date()),
  );
  protected readonly chips = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingChips(this.i18n.t().shared, vacancy, this.version()) : [];
  });
  protected readonly vacancyText = viewChild(VacancyText);
  /** The quotes of the minuses with the texts of the version it was rated by. */
  protected readonly minuses = computed((): MinusMark[] => {
    const quotes = this.loaded()?.rating?.minusQuotes ?? [];
    const rules = this.chips().flatMap((chip) =>
      chip.n === undefined ? [] : [{ n: chip.n, text: chip.text }],
    );
    return minusMarks(quotes, rules);
  });
  protected readonly quoted = computed(() => new Set(this.minuses().map((mark) => mark.n)));
  /** `Green band`, or `Watch list`. */
  protected ratingTitle(group: string): string {
    const w = this.t().review;
    const name = w.lists[group] ?? w.group(group);
    return group === WATCH_LIST ? name : this.t().vacancy.band(name);
  }
  protected readonly breakdown = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingBreakdown(this.i18n.t().shared, vacancy, this.version()) : null;
  });
  protected readonly evaluation = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy?.evaluatedAt) return null;
    return this.t().vacancy.evaluated(
      this.i18n.formats().dateTime(vacancy.evaluatedAt),
      vacancy.criteriaVersion,
    );
  });
  protected readonly rejectReason = computed(() => {
    const vacancy = this.loaded();
    const key = vacancy?.rejectReason;
    if (!key) return null;
    return reasonLabel(this.t().shared.marks, { key, label: vacancy.rejectLabel ?? keyLabel(key) });
  });
  protected readonly history = computed(() =>
    historyEvents(this.t().vacancy, this.loaded()?.history ?? []),
  );
  protected readonly notes = computed(() =>
    (this.loaded()?.decisions ?? []).map((note) => ({ date: note.at, text: note.text })),
  );
  protected readonly files = computed(() => {
    const preparation = this.loaded()?.preparation;
    if (!preparation) return [];
    return [
      ...(preparation.notePath
        ? [{ kind: this.t().vacancy.note, path: preparation.notePath }]
        : []),
      ...preparation.files.map((file) => ({
        kind: fileKind(this.t().vacancy, file.kind),
        path: file.path,
      })),
    ];
  });
  protected readonly companyData = computed(() =>
    this.company.hasValue() ? this.company.value() : null,
  );
  protected readonly reviews = computed(() =>
    reviewsText(this.t(), this.i18n.formats(), this.companyData()),
  );
  /** Watch on a rated new vacancy, Unwatch on one on the watch list. */
  protected readonly watchAction = computed<'watch' | 'unwatch' | null>(() => {
    const vacancy = this.loaded();
    if (vacancy?.status !== 'new' || !vacancy.rating) return null;
    return vacancy.watched ? 'unwatch' : 'watch';
  });
  /** The badge of a vacancy on the watch list whose company is watched too. */
  protected readonly companyWatched = computed(
    () => this.loaded()?.watched === true && this.companyData()?.watch === true,
  );
  protected duplicateNote(link: DuplicateLink): string {
    return duplicateNote(this.t().vacancy, link);
  }
  protected readonly sites = computed(() => siteMarks(this.sourceList()));
  protected readonly group = computed(() =>
    this.related.hasValue() ? this.related.value() : null,
  );

  /** "Merged into <role> · <site>, <date>" with who merged it and why. */
  protected readonly mergedNote = computed(() => {
    const vacancy = this.loaded();
    const w = this.t().vacancy;
    const d = this.t().duplicates;
    const primaryId = vacancy?.mergedInto;
    if (!primaryId) return null;
    const primary = this.primary.hasValue() ? this.primary.value() : null;
    const source = primary?.sources[0]?.source;
    const last = this.duplicateLogEntries()
      .filter((decision) => [decision.vacancyId, decision.otherId].includes(primaryId))
      .at(-1);
    return {
      id: primaryId,
      role: primary?.role ?? w.theEarlier,
      where: primary
        ? [source ? this.sourceName()(source) : '', shortDay(this.i18n.formats(), primary.postedAt)]
            .filter(Boolean)
            .join(', ')
        : '',
      why: last
        ? w.mergedBy(
            last.by === 'system' ? d.theSystem : d.youLower,
            decisionDay(this.i18n.formats(), last.at),
            decisionSentence(d, last),
          )
        : w.mergedBeforeLog,
    };
  });

  /** Every entry of the journal of duplicates with this vacancy, newest first, the other vacancy named. */
  protected readonly duplicateEvents = computed(() => {
    const members = this.group()?.members ?? [];
    const w = this.t().vacancy;
    const d = this.t().duplicates;
    return this.duplicateLogEntries().map((decision) => {
      const otherId = decision.vacancyId === this.id() ? decision.otherId : decision.vacancyId;
      const other = members.find((member) => member.vacancy.id === otherId)?.vacancy;
      const source = other?.sources[0]?.source;
      const named = other
        ? w.withOther(other.role, source ? this.sourceName()(source) : w.unknownSite)
        : '';
      return {
        date: decision.at,
        status: `${decidedBy(d, decision)}: ${verdictPill(d, decision.verdict).text.toLowerCase()}${named}`,
        text: decisionNote(d, decision),
      };
    });
  });
  protected quoteCite(criterion: string, step: 'card' | 'filter' | 'rating' | undefined): string {
    return quoteCite(this.i18n.t().shared, criterion, step);
  }

  protected rulesBadge(rules: readonly string[]): string {
    return rulesBadge(this.i18n.t().shared, rules);
  }
  protected readonly byCard = computed(() => filteredByCard(this.loaded()?.filter ?? null));
  /** The quotes of the rules it was filtered out by, one per rule. */
  protected readonly filterQuotes = computed(() => filterQuotes(this.loaded()?.filter ?? null));
  protected readonly filterQuoteTexts = computed(() =>
    this.filterQuotes().map((rule) => rule.quote),
  );
  protected readonly filterRules = computed(() =>
    (this.loaded()?.filter?.rules ?? []).map((rule) => rule.criterion),
  );

  constructor() {
    const title = inject(Title);
    effect(() => {
      const role = this.loaded()?.role;
      const t = this.t();
      const page = `${t.vacancy.title} · ${t.titles.app}`;
      title.setTitle(role ? `${role} · ${page}` : page);
    });
  }

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.vacancy, this.versions, this.sources, this.rejectReasons],
  );

  protected openPlace(placeId: string): void {
    openPlace(this.router, placeId);
  }

  protected shortlist(): void {
    this.change({ status: 'shortlisted' }, this.t().vacancy.done.shortlisted);
  }

  protected reject(reason: string): void {
    this.rejecting.set(false);
    this.change({ status: 'rejected', reason }, this.t().vacancy.done.rejected);
  }

  /** Asks first, since it cannot be taken back; the question counts as part of the write. */
  protected applied(): void {
    this.write(async (vacancy) => {
      if (!(await this.confirmation.ask(applyQuestion(this.t(), vacancy)))) return;
      this.followUps.started();
      await this.send(
        vacancy,
        () => this.api.setStatus(vacancy.id, { status: 'applied' }),
        this.t().vacancy.done.applied,
      );
    });
  }

  protected backToReview(): void {
    this.change({ status: 'new' }, this.t().vacancy.done.backToReview);
  }

  protected returnToQueue(): void {
    this.change({ status: 'fetched' }, (vacancy) => {
      const w = this.t().vacancy.done;
      // With no text it goes back to the collection, not to the filters.
      return vacancy.status === 'discovered' ? w.returnToCollect : w.returnToQueue;
    });
  }

  protected setWatched(watched: boolean): void {
    this.write((vacancy) =>
      this.send(
        vacancy,
        () => this.api.setWatched(vacancy.id, watched),
        watched ? this.t().vacancy.done.watched : this.t().vacancy.done.unwatched,
      ),
    );
  }

  /** Merges this vacancy into the one it is linked to; Split takes it back. */
  protected merge(): void {
    this.write(async (vacancy) => {
      const id = vacancy.id;
      await this.send(
        vacancy,
        () => this.api.mergeVacancy(id).then(() => this.api.readVacancy(id)),
        this.t().vacancy.done.merged,
      );
      this.reloadGroup();
    });
  }

  protected split(): void {
    this.write(async (vacancy) => {
      await this.send(
        vacancy,
        () => this.api.splitVacancy(vacancy.id),
        this.t().vacancy.done.split,
      );
      this.reloadGroup();
    });
  }

  protected openOther(id: string): void {
    void this.router.navigate(['/vacancy', id]);
  }

  protected compareWith(otherId: string): void {
    this.compareRoute.open(otherId);
  }

  protected closeCompare(): void {
    if (this.compare()) this.compareRoute.close();
  }

  /** After a merge, a split or a pair kept apart here: the group and the journal changed. */
  protected reloadGroup(): void {
    this.related.reload();
    this.duplicateLog.reload();
  }

  /** After Compare changed the pair: the vacancy may be merged or split too. */
  protected reloadAll(): void {
    this.vacancy.reload();
    this.reloadGroup();
  }

  /** As in Review: `s` shortlists, `x` opens the reasons, `Esc` closes them; `r` opens the menu of similar postings. */
  protected onKey(event: KeyboardEvent): void {
    if (ignoredKey(event) || heldKey(event)) return;
    if (this.rejecting()) {
      // The reason picker takes the keys; an Esc typed right after x can come before it listens (P35).
      if (event.key === 'Escape') this.rejecting.set(false);
      return;
    }
    if (event.key === 'r') {
      if (this.similar()?.open()) event.preventDefault();
      return;
    }
    const action = this.keyAction(event.key);
    if (!action) return;
    action();
    event.preventDefault();
  }

  /** The action of a key in the status shown; `null` when the key does nothing now. */
  private keyAction(key: string): (() => void) | null {
    if (this.busy() || !this.loaded()) return null;
    if (key === 's' && this.actions().shortlist) return () => this.shortlist();
    if (key === 'x' && this.actions().reject) return () => this.rejecting.set(true);
    return null;
  }

  protected notDuplicate(): void {
    this.write(async (vacancy) => {
      await this.send(
        vacancy,
        () => this.api.notDuplicate(vacancy.id),
        this.t().vacancy.done.kept,
        false,
      );
      this.reloadGroup();
    });
  }

  protected addNote(event: Event): void {
    event.preventDefault();
    submit(this.noteForm, async () => {
      const text = this.note().text.trim();
      const vacancy = this.loaded();
      if (text === '' || !vacancy) return;
      try {
        this.show(await this.api.addNote(vacancy.id, text));
        this.note.set({ text: '' });
        this.noteForm().reset();
        this.succeeded(vacancy, this.t().vacancy.done.noteAdded);
      } catch (error) {
        this.refused(vacancy, error);
      }
    });
  }

  private change(decision: StatusDecision, done: DoneText): void {
    this.write((vacancy) =>
      this.send(vacancy, () => this.api.setStatus(vacancy.id, decision), done),
    );
  }

  /** Runs a decision on the vacancy shown unless one runs on it already. */
  private write(action: (vacancy: VacancyDetail) => Promise<void>): void {
    const vacancy = this.loaded();
    if (!vacancy) return;
    void this.writes.run(target(vacancy.id), () => {
      this.followUps.started();
      return action(vacancy);
    });
  }

  /** Sends a decision and shows its outcome; a refusal leaves the controls as they were. */
  private async send(
    vacancy: VacancyDetail,
    request: () => Promise<VacancyDetail>,
    done: DoneText,
    movesPipeline = true,
  ): Promise<void> {
    this.message.set(null);
    try {
      const after = await request();
      this.show(after);
      this.succeeded(vacancy, typeof done === 'function' ? done(after) : done);
      if (movesPipeline) this.pipeline.reload();
    } catch (error) {
      this.refused(vacancy, error);
    }
  }

  /** Says nothing once another vacancy is shown: it would be read as about that one. */
  private succeeded(vacancy: VacancyDetail, text: string): void {
    if (vacancy.id === this.id()) this.message.set({ kind: 'ok', text });
  }

  /** A refusal is not lost when another vacancy is shown: it names the one it is about. */
  private refused(vacancy: VacancyDetail, error: unknown): void {
    const text = problemMessage(error, this.t().problem);
    this.message.set({
      kind: 'error',
      text: vacancy.id === this.id() ? text : `${vacancy.role}: ${text}`,
    });
  }

  /** The answer about another vacancy than the one shown now is not drawn. */
  private show(vacancy: VacancyDetail): void {
    if (vacancy.id !== this.id()) return;
    this.vacancy.value.set(vacancy);
  }
}
