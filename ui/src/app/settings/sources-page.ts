import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  signal,
  untracked,
} from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { focusWhenRendered } from '../shared/focus';
import { Formats, I18n } from '../i18n/i18n';
import { blockedWords, timeWords } from '../collect/cooldown-words';
import { offered, storedCountries } from '../collect/offered-sources';
import { SourceConfig } from '../api/source';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';
import { PlaceQuery } from '../api/place';
import { EditLine, EditLineTools } from '../shared/edit-line/edit-line';
import {
  NOTHING_CHOSEN,
  PlaceChoice,
  PlaceDialog,
  PlaceToStore,
} from '../shared/place-dialog/place-dialog';
import { placeOptions } from '../shared/place-dialog/place-options';
import { inCountryNames } from '../shared/place/country-names';
import { Usage } from '../shared/usage/usage';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StatusIcon } from '../shared/status-icon/status-icon';
import { Tip } from '../shared/tip/tip';
import { WriteControl, Writes } from '../shared/writes';
import { Confirmation } from '../shared/confirm/confirmation';
import { Question } from '../shared/confirm/question';
import { ItemState, newId, totalOf } from './criteria-draft';
import { CardCheckModel, CardMessage, SourceCard } from './source-card/source-card';
import { ModelOptions, ModelPlan } from '../api/model';
import { toDraft as toPlanDraft } from './ai/plan-draft';
import { chosenModel, isReady, providerIn } from './ai/task-models';
import {
  changesOf,
  isDirty,
  rebaseSource,
  LimitKey,
  limitChanged,
  LIMITS,
  liveWords,
  LocationItem,
  locationState,
  moveLocation,
  newLocation,
  reachOf,
  showLimit,
  SourceWords,
  SourceDraft,
  toDraft,
  toEdit,
  WordItem,
  WordList,
  wordState,
} from './sources-draft';

/** The keyword open in its fields or the limit, and its value when it opened, for `Esc`. */
type Editing =
  | {
      readonly source: string;
      readonly list: 'keywords';
      readonly id: number;
      readonly before: string;
      readonly isNew: boolean;
    }
  | {
      readonly source: string;
      readonly list: 'limits';
      readonly key: LimitKey;
      readonly before: number;
    };

/** The place dialog of a location: a new one, or one to change. */
interface LocationDialog {
  readonly source: string;
  readonly item: LocationItem | null;
  readonly title: string;
}

/** How a location reads: the name of its place, or its text when it has none the page knows. */
export interface LocationLine {
  readonly name: string;
  /** "The site gets “Zurich”" when the site gets another text than the name; `null` otherwise. */
  readonly hint: string | null;
  readonly linked: boolean;
  readonly tools: EditLineTools;
}

const NO_QUERY: PlaceQuery = { text: '', kinds: [] };

/**
 * The sources: a card per source with its switch, keywords, locations and limits in read mode. A keyword is edited in
 * place by its pencil; a location is chosen as a place in the place dialog, which can also store a place the server
 * knows. Each source saves on its own with its version; a 409 reads the source again and says so. A source without
 * an adapter is read only and can be removed. A source that is off and works in no chosen country has no card.
 */
@Component({
  selector: 'app-sources-page',
  imports: [SourceCard, EditLine, Usage, PlaceDialog, LoadProblem, StatusIcon, Tip, WriteControl],
  templateUrl: './sources-page.html',
  styleUrl: './sources-page.css',
})
export class SourcesPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly pipeline = inject(PipelineStore);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly confirmation = inject(Confirmation);
  protected readonly writes = inject(Writes);

  /** The source a link points at: its limits open and its name takes the focus. */
  readonly card = input<string>();

  protected readonly sources = this.api.sources();
  protected readonly limits = LIMITS;
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.sources);
  protected readonly formats = this.i18n.formats;
  protected readonly places = this.api.places();
  protected readonly modelPlan = this.api.modelPlan();
  protected readonly modelOptions = this.api.modelOptions();
  protected readonly cardCheckModel = computed<CardCheckModel | null>(() =>
    this.modelPlan.hasValue() && this.modelOptions.hasValue()
      ? { problem: this.cardCheckProblem(this.modelPlan.value(), this.modelOptions.value()) }
      : null,
  );
  protected readonly modelError = computed(() => {
    const error = this.modelPlan.error() ?? this.modelOptions.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly modelLoading = computed(
    () => this.modelPlan.status() === 'loading' || this.modelOptions.status() === 'loading',
  );
  private readonly entries = computed(() =>
    this.places.hasValue() ? inCountryNames(this.places.value().places, this.i18n.formats()) : [],
  );
  private readonly placeNames = computed(
    () => new Map(this.entries().map((entry) => [entry.place.id, entry.place.name])),
  );
  protected readonly options = computed(() => placeOptions(this.entries()));
  protected readonly dialog = signal<LocationDialog | null>(null);
  protected readonly chosen = signal<PlaceChoice>(NOTHING_CHOSEN);
  protected readonly query = signal<PlaceQuery>(NO_QUERY);
  protected readonly found = this.api.searchPlaces(() => this.query());
  protected readonly foundValue = computed(() =>
    this.found.hasValue() ? this.found.value() : null,
  );
  protected readonly searchFailed = computed(() => this.found.error() !== undefined);
  protected readonly dialogBusy = signal(false);
  protected readonly dialogError = signal<string | null>(null);

  protected readonly loadError = computed(() => {
    const error = this.sources.error() ?? this.places.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  /**
   * A draft per source; a source read again with a new version starts a new draft, unless the user typed something in
   * it: that stays, and its save says that the source changed. One with the same version keeps its edits and takes the
   * new saved state, which a reset of the limits changes without a new version.
   */
  protected readonly drafts = linkedSignal<readonly SourceConfig[], readonly SourceDraft[]>({
    source: () => (this.sources.hasValue() ? this.sources.value() : []),
    computation: (sources, previous) =>
      sources.map((source) => {
        const kept = previous?.value.find((draft) => draft.id === source.id);
        if (!kept) return toDraft(source);
        if (kept.saved.version === source.version) return { ...kept, saved: source };
        return isDirty(kept) ? kept : toDraft(source);
      }),
  });
  private readonly countries = computed(() => storedCountries(this.entries()));
  /** It only grows while the page lives: a card saved as off keeps its place and its message. */
  private readonly listed = linkedSignal<readonly string[], ReadonlySet<string>>({
    source: () =>
      this.drafts()
        .filter((draft) => offered(this.stored(draft), this.countries()))
        .map((draft) => draft.id),
    computation: (ids, previous) => new Set([...(previous?.value ?? []), ...ids]),
  });
  protected readonly cards = computed(() =>
    this.drafts().filter((draft) => this.listed().has(draft.id)),
  );
  /** The cards of a source with an adapter whose draft has no keyword: a collection finds nothing new there. */
  protected readonly wordless = computed<ReadonlySet<string>>(
    () =>
      new Set(
        this.cards()
          .filter((draft) => this.stored(draft).adapter && liveWords(draft.keywords).length === 0)
          .map((draft) => draft.id),
      ),
  );
  protected readonly editing = signal<Editing | null>(null);
  /** The sources whose limits are open from their one line into the list. */
  protected readonly openLimits = signal<ReadonlySet<string>>(new Set());
  readonly unsavedChanges = unsavedChanges(() =>
    this.drafts().reduce((total, draft) => total + totalOf(changesOf(draft)), 0),
  );
  protected readonly messages = signal<Readonly<Record<string, CardMessage>>>({});
  /** Per source, the server's words of a save refused as stale, until the source is read again. */
  protected readonly conflicts = signal<Readonly<Record<string, string>>>({});
  /** The name of the source removed last, said under the list; `null` when none was. */
  protected readonly removed = signal<string | null>(null);

  constructor() {
    // Once per link: a later read or save of the sources leaves the focus where the user put it.
    let shown: string | undefined;
    effect(() => {
      const id = this.card();
      if (!id || id === shown || !this.places.hasValue()) return;
      if (!this.cards().some((draft) => draft.id === id)) return;
      shown = id;
      untracked(() => this.showCard(id));
    });
  }

  private showCard(id: string): void {
    this.openLimits.update((open) => new Set([...open, id]));
    focusWhenRendered(this.injector, () =>
      this.host.nativeElement.querySelector<HTMLElement>(`[data-title="${CSS.escape(id)}"]`),
    );
  }

  /**
   * The source as last read. A draft the user typed in may still hold an older one in `saved`: that is what its words
   * are merged against, not what the server has.
   */
  protected stored(draft: SourceDraft): SourceConfig {
    return this.sources.value().find((source) => source.id === draft.id) ?? draft.saved;
  }

  /** The target of the writes of one card. */
  protected target(source: string): string {
    return `source:${source}`;
  }

  protected name(draft: SourceDraft): string {
    return draft.saved.badge?.name ?? draft.id;
  }

  protected dirty(draft: SourceDraft): boolean {
    return isDirty(draft);
  }

  protected wordState(item: WordItem): ItemState {
    return wordState(item);
  }

  protected locationState(item: LocationItem): ItemState {
    return locationState(item);
  }

  protected wordTools(item: WordItem): EditLineTools {
    const w = this.w();
    return { change: w.changeKeyword(item.value), remove: w.removeKeyword(item.value) };
  }

  /** A location linked to a place the page knows reads as the place; any other as its text, "not linked". */
  protected locationLine(item: LocationItem): LocationLine {
    const place = item.placeId === null ? undefined : this.placeNames().get(item.placeId);
    const name = place ?? item.query ?? '';
    const w = this.w();
    return {
      name,
      hint: place && item.query && item.query !== place ? w.siteGets(item.query) : null,
      linked: place !== undefined,
      tools: { change: w.changeLocation(name), remove: w.removeLocation(name) },
    };
  }

  private cardCheckProblem(plan: ModelPlan, options: ModelOptions): string | null {
    const w = this.w().card;
    const task = this.t().settings.aiPlan.tasks.card_check;
    const choice = toPlanDraft(plan).choices.card_check;
    if (choice.kind === 'off') return w.cardCheckOff(task);
    const model = chosenModel(options, 'card_check', choice);
    if (!model) return w.cardCheckNoModel(task);
    const provider = providerIn(options, model.provider);
    if (!provider || !isReady(provider)) return w.cardCheckNoKey(model.providerName);
    return model.gone ? w.cardCheckGone(task, model.providerName) : null;
  }

  protected reloadModel(): void {
    this.modelPlan.reload();
    this.modelOptions.reload();
  }

  protected limitState(draft: SourceDraft, key: LimitKey): ItemState {
    return limitChanged(draft, key) ? 'changed' : '';
  }

  protected reachLine(draft: SourceDraft) {
    const reach = reachOf(draft);
    return {
      searches: reach.searches,
      pages: reach.pages,
      tip: this.w().reachTip(reach.keywords, reach.locations, draft.limits.pagesPerQuery),
    };
  }

  protected reload(): void {
    this.sources.reload();
    this.places.reload();
  }

  protected show(key: LimitKey, value: number): string {
    return showLimit(this.w(), key, value);
  }

  /** When a held source may run again; `null` when it may run now, which goes unsaid. */
  protected nextRun(draft: SourceDraft): string | null {
    const at = this.stored(draft).nextRunAt;
    const now = new Date();
    if (!at || Date.parse(at) <= now.getTime()) return null;
    return timeWords(this.formats(), new Date(at), now);
  }

  protected limitsReset(draft: SourceDraft): string | null {
    const at = this.stored(draft).limitsResetAt;
    return at ? this.formats().dateTime(at) : null;
  }

  /** `blocked on page 2 · retry 12:00` while blocks hold the source; `blocked 2× in a row` when no page is known. */
  protected blocked(draft: SourceDraft): string | null {
    const t = this.i18n.t();
    const source = this.stored(draft);
    const words = blockedWords(t.collect, source);
    if (!words) return null;
    const page = source.blockedSearchPage;
    return t.digest.sourceNote(
      page === null ? words : t.digest.blockedOnPage(page),
      this.nextRun(draft),
    );
  }

  protected isEditingWord(source: string, item: WordItem): boolean {
    const editing = this.editing();
    return (
      editing !== null &&
      editing.source === source &&
      editing.list === 'keywords' &&
      editing.id === item.id
    );
  }

  protected isEditingLimit(source: string, key: LimitKey): boolean {
    const editing = this.editing();
    return (
      editing !== null &&
      editing.source === source &&
      editing.list === 'limits' &&
      editing.key === key
    );
  }

  /** The value of the open item when it opened: the input starts from it and does not follow the typing. */
  protected before(): string | number {
    return this.editing()?.before ?? '';
  }

  private draftOf(id: string): SourceDraft | undefined {
    return this.drafts().find((draft) => draft.id === id);
  }

  private change(id: string, change: (draft: SourceDraft) => SourceDraft): void {
    this.drafts.update((drafts) =>
      drafts.map((draft) => (draft.id === id ? change(draft) : draft)),
    );
    this.unsay(id);
    this.removed.set(null);
  }

  private changeWords(
    id: string,
    change: (items: readonly WordItem[]) => readonly WordItem[],
  ): void {
    this.change(id, (draft) => ({ ...draft, keywords: change(draft.keywords) }));
  }

  private changeLocations(
    id: string,
    change: (items: readonly LocationItem[]) => readonly LocationItem[],
  ): void {
    this.change(id, (draft) => ({ ...draft, locations: change(draft.locations) }));
  }

  protected open(source: string, item: WordItem): void {
    if (this.isEditingWord(source, item)) return;
    this.closeCurrent(false);
    this.editing.set({
      source,
      list: 'keywords',
      id: item.id,
      before: item.value,
      isNew: item.orig === null,
    });
  }

  protected openLimit(source: string, key: LimitKey): void {
    if (this.isEditingLimit(source, key)) return;
    const draft = this.draftOf(source);
    if (!draft) return;
    this.closeCurrent(false);
    this.editing.set({ source, list: 'limits', key, before: draft.limits[key] });
  }

  protected add(source: string): void {
    this.closeCurrent(false);
    const item: WordItem = { id: newId(), value: '', orig: null, removed: false };
    this.changeWords(source, (items) => [...items, item]);
    this.editing.set({ source, list: 'keywords', id: item.id, before: '', isNew: true });
  }

  protected close(focusBack: boolean): void {
    this.closeCurrent(focusBack);
  }

  /** Closes the open item, keeping its change; a new word left blank is dropped. */
  private closeCurrent(focusBack: boolean): void {
    const editing = this.editing();
    this.editing.set(null);
    if (!editing || editing.list === 'limits') return;
    const item = this.draftOf(editing.source)?.keywords.find((it) => it.id === editing.id);
    if (item && item.orig === null && !item.value.trim()) {
      this.drop(editing.source, 'keywords', item.id, focusBack);
    }
  }

  /** Takes a new item out of the draft; Add of its list gets the focus when the user's action had it. */
  private drop(source: string, list: WordList, id: number, focusBack: boolean): void {
    if (list === 'keywords') {
      this.changeWords(source, (items) => items.filter((item) => item.id !== id));
    } else {
      this.changeLocations(source, (items) => items.filter((item) => item.id !== id));
    }
    if (focusBack) {
      afterNextRender(
        () =>
          this.host.nativeElement
            .querySelector<HTMLButtonElement>(`[data-add="${source}:${list}"]`)
            ?.focus(),
        { injector: this.injector },
      );
    }
  }

  /** `Esc`: the item gets back its value from when it opened; a new word left blank then is dropped. */
  protected cancel(): void {
    const editing = this.editing();
    if (!editing) return;
    this.editing.set(null);
    if (editing.list === 'limits') {
      this.change(editing.source, (draft) => ({
        ...draft,
        limits: { ...draft.limits, [editing.key]: editing.before },
      }));
      return;
    }
    if (editing.isNew && !editing.before.trim()) {
      this.drop(editing.source, 'keywords', editing.id, true);
      return;
    }
    this.changeWords(editing.source, (items) =>
      items.map((item) => (item.id === editing.id ? { ...item, value: editing.before } : item)),
    );
  }

  /** The bin, or Remove in the fields: a saved word stays struck through until the save, a new one is gone. */
  protected removeWord(source: string, item: WordItem): void {
    if (this.isEditingWord(source, item)) this.editing.set(null);
    if (item.orig === null) {
      this.drop(source, 'keywords', item.id, true);
      return;
    }
    this.changeWords(source, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: true } : it)),
    );
  }

  protected undoWord(source: string, item: WordItem): void {
    this.changeWords(source, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: false } : it)),
    );
  }

  /** The bin of a location: a saved one stays struck through until the save, a new one is gone. */
  protected removeLocation(source: string, item: LocationItem): void {
    if (item.orig === null) {
      this.drop(source, 'locations', item.id, true);
      return;
    }
    this.changeLocations(source, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: true } : it)),
    );
  }

  protected undoLocation(source: string, item: LocationItem): void {
    this.changeLocations(source, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: false } : it)),
    );
  }

  /** The pencil of a location or Add a location: the place dialog with one place to choose. */
  protected pickLocation(source: string, item: LocationItem | null): void {
    const draft = this.draftOf(source);
    if (!draft) return;
    this.closeCurrent(false);
    const name = item ? this.locationLine(item).name : '';
    this.chosen.set({ ...NOTHING_CHOSEN, placeIds: item?.placeId ? [item.placeId] : [] });
    this.query.set(NO_QUERY);
    this.dialogError.set(null);
    this.dialog.set({
      source,
      item,
      title: item ? this.w().changeLocation(name) : this.w().addLocationTo(this.name(draft)),
    });
  }

  /** A place chosen in the dialog: the location moves to it, or a new one stands in it. */
  protected choose(placeId: string): void {
    const dialog = this.dialog();
    this.dialog.set(null);
    if (!dialog) return;
    const item = dialog.item;
    if (item === null) {
      this.changeLocations(dialog.source, (items) => [...items, newLocation(placeId)]);
      return;
    }
    this.changeLocations(dialog.source, (items) =>
      items.map((it) => (it.id === item.id ? moveLocation(it, placeId) : it)),
    );
  }

  /** A place the server knows, stored with what stands above it, then chosen. */
  protected async store(place: PlaceToStore): Promise<void> {
    this.dialogBusy.set(true);
    this.dialogError.set(null);
    try {
      const created = await this.api.createPlace(place.path);
      this.places.reload();
      this.pipeline.reload();
      this.choose(created.id);
    } catch (error) {
      this.dialogError.set(problemMessage(error, this.t().problem));
    } finally {
      this.dialogBusy.set(false);
    }
  }

  /** Sets the open item from its input. */
  protected set(event: Event): void {
    const editing = this.editing();
    if (!editing) return;
    const text = (event.target as HTMLInputElement).value;
    if (editing.list === 'limits') {
      this.change(editing.source, (draft) => ({
        ...draft,
        limits: { ...draft.limits, [editing.key]: text === '' ? NaN : Number(text) },
      }));
      return;
    }
    this.changeWords(editing.source, (items) =>
      items.map((item) => (item.id === editing.id ? { ...item, value: text } : item)),
    );
  }

  protected limitsToggled(source: string, event: Event): void {
    const open = (event.target as HTMLDetailsElement).open;
    if (open === this.openLimits().has(source)) return;
    this.openLimits.update((ids) =>
      open ? new Set([...ids, source]) : new Set([...ids].filter((id) => id !== source)),
    );
  }

  protected toggle(source: string, enabled: boolean): void {
    this.change(source, (draft) => ({ ...draft, enabled }));
  }

  protected toggleCardCheck(source: string, cardCheck: boolean): void {
    this.change(source, (draft) => ({ ...draft, cardCheck }));
  }

  /** Back to the saved source; after a refused save that is read again. */
  protected discard(source: string): void {
    const draft = this.draftOf(source);
    if (!draft) return;
    if (this.editing()?.source === source) this.editing.set(null);
    this.change(source, () => toDraft(this.stored(draft)));
    focusWhenRendered(this.injector, () =>
      this.host.nativeElement.querySelector<HTMLElement>(`[data-title="${source}"]`),
    );
    if (source in this.conflicts()) {
      this.settle(source);
      // The card stays busy until it has the stored version: a save over the old one would be refused.
      void this.writes.run(this.target(source), () => this.readAgain(source));
    }
  }

  /** Reads the source as stored and puts the user's unsaved changes back on top. */
  protected async reloadKeeping(source: string): Promise<void> {
    let stored: SourceConfig | undefined;
    try {
      stored = (await this.api.readSources()).find((it) => it.id === source);
    } catch (error) {
      this.conflict(source, problemMessage(error, this.t().problem));
      return;
    }
    const draft = this.draftOf(source);
    if (!stored || !draft) return;
    this.closeCurrent(false);
    const rebased = rebaseSource(this.draftOf(source) ?? draft, stored);
    this.put(source, stored);
    this.drafts.update((drafts) => drafts.map((it) => (it.id === source ? rebased : it)));
    this.settle(source);
    const words = this.t().settings;
    this.say(source, {
      kind: 'ok',
      text: isDirty(rebased) ? words.rebased : words.alreadyStored,
    });
    this.focusNote(source);
  }

  private conflict(source: string, text: string): void {
    this.conflicts.update((conflicts) => ({ ...conflicts, [source]: text }));
  }

  private settle(source: string): void {
    this.conflicts.update((conflicts) => {
      const rest = { ...conflicts };
      delete rest[source];
      return rest;
    });
  }

  private put(source: string, stored: SourceConfig): void {
    this.sources.value.update((list) => list.map((it) => (it.id === source ? stored : it)));
  }

  private focusNote(source: string): void {
    focusWhenRendered(this.injector, () =>
      this.host.nativeElement.querySelector<HTMLElement>(`[data-note="${source}"]`),
    );
  }

  protected save(source: string): Promise<void> {
    return this.writes.run(this.target(source), () => this.sendDraft(source));
  }

  private async sendDraft(source: string): Promise<void> {
    if (this.editing()?.source === source) this.closeCurrent(false);
    const draft = this.draftOf(source);
    if (!draft) return;
    const name = this.name(draft);
    this.settle(source);
    this.unsay(source);
    try {
      const saved = await this.api.saveSource(source, toEdit(draft));
      this.put(source, saved);
      this.drafts.update((drafts) => drafts.map((it) => (it.id === source ? toDraft(saved) : it)));
      this.pipeline.reload();
      this.say(source, { kind: 'ok', text: this.savedWords(saved, name) });
      this.focusNote(source);
    } catch (error) {
      const text = problemMessage(error, this.t().problem);
      if (error instanceof HttpErrorResponse && error.status === 409) this.conflict(source, text);
      else {
        this.say(source, { kind: 'error', text });
        this.focusNote(source);
      }
    }
  }

  private savedWords(saved: SourceConfig, name: string): string {
    if (!saved.enabled) return this.w().savedOff(name);
    return saved.keywords.length === 0 ? this.w().savedOnNoWords(name) : this.w().savedOn(name);
  }

  /** Asks first. The source leaves the list once the server forgot it; a refusal is said in its card. */
  protected remove(source: string): Promise<void> {
    return this.writes.run(this.target(source), () => this.askAndRemove(source));
  }

  private async askAndRemove(source: string): Promise<void> {
    const draft = this.draftOf(source);
    if (!draft) return;
    const name = this.name(draft);
    try {
      if (!(await this.confirmation.ask(removeQuestion(this.w(), name)))) return;
      this.unsay(source);
      await this.api.removeSource(source, this.stored(draft).version);
      this.sources.value.update((list) => list.filter((it) => it.id !== source));
      this.pipeline.reload();
      this.removed.set(name);
      this.focusRemoved();
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 409) await this.readAgain(source);
      this.say(source, { kind: 'error', text: problemMessage(error, this.t().problem) });
    }
  }

  /** Takes this one source as the server has it now, so the next try carries its version; the drafts of others stay. */
  private async readAgain(source: string): Promise<void> {
    try {
      const stored = (await this.api.readSources()).find((it) => it.id === source);
      if (!stored) return;
      this.put(source, stored);
    } catch {
      // The refusal that led here is said all the same; the next try is refused again and reads again.
    }
  }

  private focusRemoved(): void {
    focusWhenRendered(this.injector, () =>
      this.host.nativeElement.querySelector<HTMLElement>('[data-removed]'),
    );
  }

  /**
   * Reads the sources first, as the card's numbers may be stale; asks with the fresh ones, or says there is nothing to
   * reset. The focus goes back to the button whatever the answer.
   */
  protected resetLimits(source: string): Promise<void> {
    return this.writes.run(this.target(source), () => this.askAndReset(source));
  }

  private async askAndReset(source: string): Promise<void> {
    const fresh = await this.readFresh(source);
    if (!fresh) return;
    const name = this.name(fresh);
    const stored = this.stored(fresh);
    if (nothingToReset(stored)) {
      this.say(source, {
        kind: 'ok',
        text: this.w().nothingToReset(name),
      });
      this.focusReset(source);
      return;
    }
    const question = resetQuestion(this.w(), this.formats(), stored, name);
    if (!(await this.confirmation.ask(question))) return;
    // Now, not after the answer of the server: the busy button keeps the focus, and the user may take it elsewhere.
    this.focusReset(source);
    try {
      const reset = await this.api.resetSourceLimits(source);
      this.sources.value.update((list) => list.map((it) => (it.id === source ? reset : it)));
      this.pipeline.reload();
      this.say(source, {
        kind: 'ok',
        text: this.w().resetDone(name, reset.limits.requestsPerDay),
      });
    } catch (error) {
      const running = error instanceof HttpErrorResponse && error.status === 409;
      if (running) await this.readFresh(source, false);
      this.say(source, {
        kind: 'error',
        text: running ? this.w().resetRunning(name) : problemMessage(error, this.t().problem),
      });
    }
  }

  /**
   * Puts the source as the server has it now into the page; a failed read is said in the card when {@code sayFailure}.
   * Only this one: a list read while another card saves may hold that card's older state.
   */
  private async readFresh(source: string, sayFailure = true): Promise<SourceDraft | undefined> {
    try {
      const stored = (await this.api.readSources()).find((it) => it.id === source);
      if (stored) this.put(source, stored);
      else this.sources.value.update((list) => list.filter((it) => it.id !== source));
      return this.draftOf(source);
    } catch (error) {
      if (sayFailure) {
        this.say(source, { kind: 'error', text: problemMessage(error, this.t().problem) });
        this.focusReset(source);
      }
      return undefined;
    }
  }

  private focusReset(source: string): void {
    afterNextRender(
      () =>
        this.host.nativeElement
          .querySelector<HTMLButtonElement>(`[data-reset="${source}"]`)
          ?.focus(),
      { injector: this.injector },
    );
  }

  private unsay(source: string): void {
    this.messages.update(({ [source]: _, ...rest }) => rest);
  }

  private say(source: string, message: CardMessage): void {
    this.messages.update((messages) => ({ ...messages, [source]: message }));
  }
}

function cooldownEnd(formats: Formats, source: SourceConfig): string | null {
  const at = source.nextRunAt;
  return source.nextRunReason === 'blocked' && at ? formats.dateTime(at) : null;
}

function nothingToReset(source: SourceConfig): boolean {
  const at = source.nextRunAt;
  return source.requestsToday === 0 && (!at || new Date(at).getTime() <= Date.now());
}

function removeQuestion(w: SourceWords, name: string): Question {
  return { title: w.removeTitle(name), text: w.removeText, confirm: w.removeSource };
}

function resetQuestion(
  w: SourceWords,
  formats: Formats,
  source: SourceConfig,
  name: string,
): Question {
  const interval = showLimit(w, 'minIntervalMinutes', source.limits.minIntervalMinutes);
  return {
    title: w.resetTitle(name),
    text: w.resetText(
      source.requestsToday,
      source.limits.requestsPerDay,
      interval,
      cooldownEnd(formats, source),
    ),
    confirm: w.resetLimits,
  };
}
