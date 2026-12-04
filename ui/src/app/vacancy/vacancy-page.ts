import { CompanyLogos } from '../api/company-logos';
import {
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  TemplateRef,
  viewChild,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { form, FormField, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { keyLabel } from '../shared/key-label';
import { StatusDecision, VacancyDetail } from '../api/vacancy';
import { WATCH_LIST } from '../api/review';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { CompareHost } from '../duplicates/compare-host';
import {
  decidedBy,
  decisionDay,
  decisionSentence,
  verdictPill,
} from '../duplicates/duplicate-words';
import { Similar, siteMarks } from '../duplicates/similar';
import { injectCompareRoute } from '../routing/compare-route';
import { injectBackLink } from '../routing/back-link';
import { ignoredKey } from '../shared/keys';
import { groupName } from '../evaluate/evaluate-page';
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
import { filterQuotes, quoteCite, rulesBadge, statusPill } from '../shared/status-words';
import { Timeline } from '../shared/timeline/timeline';
import { MinusMark, minusMarks, VacancyText } from '../shared/vacancy-text/vacancy-text';
import {
  duplicateNote,
  historyEvents,
  ratingBreakdown,
  ratingChips,
  recentRedFlags,
  statusActions,
} from './vacancy-view';
import { I18n } from '../i18n/i18n';

const AT = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });

/**
 * One vacancy with everything stored about it: text, its score and why, the filter quote, the company's red
 * flags and brief, the user's notes and the history. The user changes its status and adds notes here.
 */
@Component({
  selector: 'app-vacancy-page',
  imports: [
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
  ],
  templateUrl: './vacancy-page.html',
  styleUrl: './vacancy-page.css',
  host: { class: 'screen no-side', '(document:keydown)': 'onKey($event)' },
})
export class VacancyPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  protected readonly logos = inject(CompanyLogos);
  private readonly pipeline = inject(PipelineStore);
  private readonly router = inject(Router);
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
  protected readonly related = this.api.related(() => this.id());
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
  protected readonly busy = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  protected readonly note = signal({ text: '' });
  protected readonly noteForm = form(this.note);

  protected readonly reasons = computed(() => this.rejectReasons.value());
  protected readonly status = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? statusPill(this.i18n.t().shared, vacancy.status) : null;
  });
  protected readonly actions = computed(() => {
    const vacancy = this.loaded();
    return statusActions(vacancy?.status ?? '', !!vacancy?.preparation);
  });
  private readonly sourceName = computed(() => {
    const names = new Map(this.sources.value().map((s) => [s.id, s.badge?.name ?? s.id]));
    return (id: string) => names.get(id) ?? id;
  });
  private readonly placeFact = viewChild<TemplateRef<unknown>>('placeFact');
  protected readonly placeLink = placeLink;
  protected readonly facts = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy) return [];
    return vacancyFacts(vacancy, this.sourceName(), this.placeFact());
  });
  private readonly version = computed(() => {
    const number = this.loaded()?.criteriaVersion;
    return this.versions.value().find((version) => version.version === number) ?? null;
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
    return groupName(group) + (group === WATCH_LIST ? '' : ' band');
  }
  protected readonly breakdown = computed(() => {
    const vacancy = this.loaded();
    return vacancy ? ratingBreakdown(this.i18n.t().shared, vacancy, this.version()) : null;
  });
  protected readonly evaluation = computed(() => {
    const vacancy = this.loaded();
    if (!vacancy?.evaluatedAt) return null;
    const version =
      vacancy.criteriaVersion === null ? '' : `, criteria version ${vacancy.criteriaVersion}`;
    return `Evaluated ${AT.format(new Date(vacancy.evaluatedAt))}${version}.`;
  });
  protected readonly rejectReason = computed(() => {
    const vacancy = this.loaded();
    const key = vacancy?.rejectReason;
    if (!key) return null;
    return vacancy.rejectLabel ?? keyLabel(key);
  });
  protected readonly history = computed(() => historyEvents(this.loaded()?.history ?? []));
  protected readonly notes = computed(() =>
    (this.loaded()?.decisions ?? []).map((note) => ({ date: note.at, text: note.text })),
  );
  protected readonly files = computed(() => {
    const preparation = this.loaded()?.preparation;
    if (!preparation) return [];
    return [
      ...(preparation.notePath ? [{ kind: 'Note', path: preparation.notePath }] : []),
      ...preparation.files.map((file) => ({ kind: keyLabel(file.kind), path: file.path })),
    ];
  });
  protected readonly companyData = computed(() =>
    this.company.hasValue() ? this.company.value() : null,
  );
  protected readonly reviews = computed(() => reviewsText(this.companyData()));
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
  protected readonly duplicateNote = duplicateNote;
  protected readonly sites = computed(() => siteMarks(this.sources.value()));
  protected readonly group = computed(() =>
    this.related.hasValue() ? this.related.value() : null,
  );

  /** "Merged into <role> · <site>, <date>" with who merged it and why. */
  protected readonly mergedNote = computed(() => {
    const vacancy = this.loaded();
    const primaryId = vacancy?.mergedInto;
    if (!primaryId) return null;
    const primary = this.primary.hasValue() ? this.primary.value() : null;
    const source = primary?.sources[0]?.source;
    const last = this.duplicateLogEntries()
      .filter((decision) => [decision.vacancyId, decision.otherId].includes(primaryId))
      .at(-1);
    return {
      id: primaryId,
      role: primary?.role ?? 'the earlier vacancy',
      where: primary
        ? [source ? this.sourceName()(source) : '', shortDay(primary.postedAt)]
            .filter(Boolean)
            .join(', ')
        : '',
      why: last
        ? `By ${last.by === 'system' ? 'the system' : 'you'}, ${decisionDay(last.at)}: ${decisionSentence(last)}`
        : 'Merged before the log of decisions.',
    };
  });

  /** Every entry of the journal of duplicates with this vacancy, newest first, the other vacancy named. */
  protected readonly duplicateEvents = computed(() => {
    const members = this.group()?.members ?? [];
    return this.duplicateLogEntries().map((decision) => {
      const otherId = decision.vacancyId === this.id() ? decision.otherId : decision.vacancyId;
      const other = members.find((member) => member.vacancy.id === otherId)?.vacancy;
      const source = other?.sources[0]?.source;
      const named = other
        ? ` with ${other.role} (${source ? this.sourceName()(source) : 'unknown site'})`
        : '';
      return {
        date: decision.at,
        status: `${decidedBy(decision)}: ${verdictPill(decision.verdict).text.toLowerCase()}${named}`,
        text: decisionSentence(decision),
      };
    });
  });
  protected quoteCite(criterion: string, step: 'filter' | 'rating' | undefined): string {
    return quoteCite(this.i18n.t().shared, criterion, step);
  }

  protected rulesBadge(rules: readonly string[]): string {
    return rulesBadge(this.i18n.t().shared, rules);
  }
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
      title.setTitle(role ? `${role} · Vacancy · jobs-crawler` : 'Vacancy · jobs-crawler');
    });
  }

  protected readonly loadError = computed(() => {
    const error = this.vacancy.error();
    return error ? problemMessage(error) : null;
  });

  protected openPlace(placeId: string): void {
    openPlace(this.router, placeId);
  }

  protected shortlist(): void {
    void this.change({ status: 'shortlisted' }, 'Shortlisted. Prepare it with /jobs prepare.');
  }

  protected reject(reason: string): void {
    this.rejecting.set(false);
    void this.change({ status: 'rejected', reason }, 'Rejected.');
  }

  protected applied(): void {
    void this.change(
      { status: 'applied' },
      'Marked as applied today. Change the channel and date in Applied.',
    );
  }

  protected backToReview(): void {
    void this.change({ status: 'new' }, 'Back in Review: decide on it there again.');
  }

  protected returnToQueue(): void {
    void this.change({ status: 'fetched' }, 'Back in the queue of the filters.');
  }

  protected setWatched(watched: boolean): void {
    void this.request(
      () => this.api.setWatched(this.id(), watched),
      watched ? 'Watched: it waits in the Watch list.' : 'Unwatched: back in its band.',
    );
  }

  /** Merges this vacancy into the one it is linked to; Split takes it back. */
  protected merge(): void {
    const id = this.id();
    void this.request(
      () => this.api.mergeVacancy(id).then(() => this.api.readVacancy(id)),
      'Merged. Split takes it back.',
    ).then(() => this.reloadGroup());
  }

  protected split(): void {
    void this.request(
      () => this.api.splitVacancy(this.id()),
      'Split: no link is left, and the agent evaluates it anew.',
    ).then(() => this.reloadGroup());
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
    if (ignoredKey(event)) return;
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

  protected async notDuplicate(): Promise<void> {
    this.busy.set(true);
    this.message.set(null);
    try {
      this.show(await this.api.notDuplicate(this.id()));
      this.message.set({ kind: 'ok', text: 'Kept as two vacancies.' });
      this.reloadGroup();
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error) });
    } finally {
      this.busy.set(false);
    }
  }

  protected addNote(event: Event): void {
    event.preventDefault();
    submit(this.noteForm, async () => {
      const text = this.note().text.trim();
      if (text === '') return;
      try {
        this.show(await this.api.addNote(this.id(), text));
        this.note.set({ text: '' });
        this.noteForm().reset();
        this.message.set({ kind: 'ok', text: 'Note added.' });
      } catch (error) {
        this.message.set({ kind: 'error', text: problemMessage(error) });
      }
    });
  }

  private change(decision: StatusDecision, done: string): Promise<void> {
    return this.request(() => this.api.setStatus(this.id(), decision), done);
  }

  private async request(send: () => Promise<VacancyDetail>, done: string): Promise<void> {
    this.busy.set(true);
    this.message.set(null);
    try {
      this.show(await send());
      this.message.set({ kind: 'ok', text: done });
      this.pipeline.reload();
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error) });
    } finally {
      this.busy.set(false);
    }
  }

  private show(vacancy: VacancyDetail): void {
    this.vacancy.value.set(vacancy);
  }
}
