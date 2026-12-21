import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  linkedSignal,
  signal,
  viewChild,
  viewChildren,
} from '@angular/core';
import { I18n } from '../i18n/i18n';
import { JobsApi } from '../api/jobs-api';
import { CriteriaVersion } from '../api/criteria';
import { problemMessage } from '../api/problem';
import { failedReads, readList } from '../api/failed-reads';
import { PipelineStore } from '../pipeline/pipeline-store';
import { HasUnsavedChanges, unsavedChanges } from '../routing/unsaved-changes';
import { ChipPicker } from '../shared/chip-picker/chip-picker';
import { CellTemplate, Column, DataTable, TableRow } from '../shared/data-table/data-table';
import { EditLine } from '../shared/edit-line/edit-line';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { WriteControl } from '../shared/writes';
import { SaveBar } from '../shared/save-bar/save-bar';
import { signed } from '../shared/score/score';
import { SaveConflict } from '../shared/save-conflict/save-conflict';
import { focusWhenRendered } from '../shared/focus';
import {
  changesOf,
  CriteriaDraft,
  DraftItem,
  HardRuleFields,
  isBlank,
  ItemState,
  keyPreview,
  ListKey,
  newId,
  nextNumber,
  onlyWeightsChanged,
  rebaseCriteria,
  signedWeight,
  stateOf,
  strongestFirst,
  toBody,
  toDraft,
  totalOf,
  WeightedFields,
  weightedName,
  withCountryToggled,
} from './criteria-draft';
import { offeredCountries } from './allowed-countries';
import { CriteriaPart } from './criteria-part/criteria-part';

/** The built-in mark: the agent's own words when no hard rule fits, up to this many characters. */
const OTHER_MAX = 30;

type Fields = HardRuleFields | WeightedFields;

/** The countries of a hard rule as the page shows them. */
interface AllowedCountries {
  /** Whether the rule rejects: only then does it check countries. */
  readonly checks: boolean;
  readonly names: readonly string[];
  /** The countries of the rule read as text; empty when there are none to say. */
  readonly line: string;
}

/** The item open in its fields and its fields when it opened, for `Esc`; `notes` for the notes. */
type Editing =
  | {
      readonly list: ListKey;
      readonly id: number;
      readonly before: Fields;
      readonly isNew: boolean;
    }
  | { readonly list: 'notes'; readonly before: string };

interface VersionRow {
  readonly version: number;
  readonly created: string;
  readonly current: boolean;
}

/**
 * The criteria in read mode, each item edited in place, and one save for the page. A save makes a new
 * version; before it the page says how many evaluated vacancies would go back to the filters, and the user saves
 * with or without evaluating them again. A change of weights and labels only is saved at once.
 */
@Component({
  selector: 'app-criteria-page',
  imports: [
    DataTable,
    CellTemplate,
    EditLine,
    SaveBar,
    SaveConflict,
    CriteriaPart,
    LoadProblem,
    WriteControl,
    ChipPicker,
  ],
  templateUrl: './criteria-page.html',
  styleUrl: './criteria-page.css',
})
export class CriteriaPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  private readonly pipeline = inject(PipelineStore);
  private readonly injector = inject(Injector);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.criteria);

  protected readonly criteria = this.api.criteria();
  protected readonly versions = this.api.criteriaVersions();
  private readonly places = this.api.places();
  private readonly presets = this.api.onboardingCountries();
  protected readonly otherMax = OTHER_MAX;
  protected readonly signed = signed;
  protected readonly keyPreview = keyPreview;
  protected readonly weightedName = weightedName;

  protected readonly sides = computed(() => {
    const w = this.w();
    return [
      { list: 'plus', title: w.pluses, add: w.addPlus, one: w.newPlus, empty: w.noPluses },
      { list: 'minus', title: w.minuses, add: w.addMinus, one: w.newMinus, empty: w.noMinuses },
    ] as const;
  });
  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly note = viewChild<ElementRef<HTMLElement>>('note');
  private readonly hardPart = viewChild.required<CriteriaPart>('hardPart');
  /** The parts of the pluses and the minuses, in the order of `sides`. */
  private readonly weightedParts = viewChildren<CriteriaPart>('weightedPart');

  protected readonly notConfigured = computed(() => {
    const error = this.criteria.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  /** The active criteria as a read that failed; none saved yet is not a failure. */
  private readonly activeRead = {
    error: computed(() => (this.notConfigured() ? undefined : this.criteria.error())),
    reload: () => this.criteria.reload(),
  };
  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.activeRead, this.versions, this.places, this.presets],
  );
  /**
   * The versions as last read, kept when a later read fails; `null` until the first answer. The page needs them
   * before an edit: a number removed in any of them is not given again.
   */
  protected readonly knownVersions = linkedSignal<
    CriteriaVersion[] | null,
    CriteriaVersion[] | null
  >({
    source: () =>
      this.versions.isLoading() || !this.versions.hasValue() ? null : this.versions.value(),
    computation: (read, previous) => read ?? previous?.value ?? null,
  });
  private readonly history = computed(() => this.knownVersions() ?? []);
  protected readonly ready = computed(
    () =>
      (this.criteria.hasValue() || this.notConfigured()) &&
      this.knownVersions() !== null &&
      this.places.status() !== 'loading' &&
      this.presets.status() !== 'loading',
  );
  protected readonly active = computed(() =>
    this.criteria.hasValue() ? this.criteria.value() : null,
  );
  protected readonly savedAt = computed(() => {
    const active = this.active();
    return active ? this.i18n.formats().moment(active.createdAt, new Date()) : '';
  });

  /** The criteria being edited, item by item against the active version. */
  protected readonly draft = linkedSignal<CriteriaVersion | null, CriteriaDraft>({
    source: this.active,
    computation: (active) => toDraft(active),
  });
  /** The version the draft started from. */
  protected readonly base = linkedSignal(() => this.active()?.version ?? null);
  protected readonly editing = signal<Editing | null>(null);
  /** How many vacancies a save sends back; set while the user confirms the save. */
  protected readonly confirming = signal<number | null>(null);
  private readonly cancelSave = viewChild<ElementRef<HTMLButtonElement>>('cancelSave');
  private readonly saveBar = viewChild(SaveBar);
  protected readonly saving = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** The server's words of a save refused as stale; `null` once the stored version is read again. */
  protected readonly conflict = signal<string | null>(null);

  protected readonly changes = computed(() => changesOf(this.draft()));
  readonly unsavedChanges = unsavedChanges(() => totalOf(this.changes()));
  /** The number the server gives the next version. */
  protected readonly nextVersion = computed(
    () =>
      Math.max(this.active()?.version ?? 0, ...this.history().map((version) => version.version)) +
      1,
  );
  /** The highest number of a plus and of a minus in any version: a removed number is not given again. */
  private readonly usedNumbers = computed(() => {
    const highest = (side: 'plus' | 'minus') =>
      Math.max(0, ...this.history().flatMap((version) => version[side].map((r) => r.n)));
    return { plus: highest('plus'), minus: highest('minus') };
  });

  /** Pluses and minuses strongest first; the item open in its fields keeps its place until it closes. */
  protected readonly ordered = computed(() => {
    const editing = this.editing();
    const weightOf = (item: DraftItem<WeightedFields>) =>
      editing && editing.list !== 'notes' && editing.id === item.id
        ? (editing.before as WeightedFields).weight
        : item.value.weight;
    return {
      plus: strongestFirst(this.draft().plus, weightOf),
      minus: strongestFirst(this.draft().minus, weightOf),
    };
  });

  /** Whether the countries to choose from are read; without them the picker is left out. */
  protected readonly countriesRead = computed(
    () => this.places.hasValue() && this.presets.hasValue(),
  );
  /**
   * The countries offered to a rule: those with a preset, those of the stored places and every one a rule of the
   * draft allows or allowed when saved, so that a chip stays when it is released.
   */
  private readonly countries = computed(() =>
    offeredCountries(
      this.places.hasValue() ? this.places.value().places : [],
      [
        ...readList(this.presets).map((preset) => preset.code),
        ...this.draft().hardRules.flatMap((item) => [
          ...item.value.countries,
          ...(item.orig?.countries ?? []),
        ]),
      ],
      this.i18n.formats(),
    ),
  );
  protected readonly countryNames = computed(() => this.countries().map((country) => country.name));
  /** By the id of the item of each hard rule of the draft. */
  protected readonly allowed = computed<Record<number, AllowedCountries>>(() => {
    const countries = this.countries();
    const formats = this.i18n.formats();
    const w = this.w();
    return Object.fromEntries(
      this.draft().hardRules.map(({ id, value }) => {
        const checks = value.fail.trim() !== '';
        const names = countries
          .filter((country) => value.countries.includes(country.code))
          .map((country) => country.name);
        const line = checks && names.length > 0 ? w.allowedIn(formats.list(names)) : '';
        return [id, { checks, names, line }];
      }),
    );
  });

  /** The scale of the score by the draft: the raw sums that score 0 and 100, and the bands. */
  protected readonly scale = computed(() => {
    const sum = (items: readonly DraftItem<WeightedFields>[]) =>
      items
        .filter((item) => !item.removed)
        .reduce((total, item) => total + (Number(item.value.weight) || 0), 0);
    const draft = this.draft();
    const bands = this.active()
      ?.bands.map(
        (band) => `${this.t().shared.bands[band.key] ?? band.label} ${band.from}–${band.to}`,
      )
      .join(', ');
    return this.w().scale(sum(draft.minus), sum(draft.plus), bands ?? '');
  });

  protected readonly versionColumns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    return [
      { key: 'version', header: c.version, num: true },
      { key: 'created', header: c.created, muted: true, nowrap: true },
      { key: 'action', header: c.action },
    ];
  });
  protected readonly versionRows = computed<TableRow<VersionRow>[]>(() =>
    this.history().map((version) => ({
      key: String(version.version),
      data: {
        version: version.version,
        created: this.i18n.formats().moment(version.createdAt, new Date()),
        current: version.version === this.active()?.version,
      },
    })),
  );

  protected readonly versionCount = computed(() =>
    this.i18n.formats().number(this.versionRows().length),
  );

  protected stateOf(list: ListKey, item: DraftItem<Fields>): ItemState {
    return stateOf(list, item);
  }

  protected isEditing(list: ListKey, item: DraftItem<Fields>): boolean {
    const editing = this.editing();
    return editing !== null && editing.list === list && editing.id === item.id;
  }

  /** The fields of the open item when it opened: the inputs start from them and do not follow the typing. */
  protected beforeRule(): HardRuleFields {
    return this.before() as HardRuleFields;
  }

  protected beforeWeighted(): WeightedFields {
    return this.before() as WeightedFields;
  }

  private before(): Fields {
    const editing = this.editing();
    if (!editing || editing.list === 'notes') throw new Error('No item is open');
    return editing.before;
  }

  protected notesBefore(): string {
    const editing = this.editing();
    return editing?.list === 'notes' ? editing.before : '';
  }

  private items(draft: CriteriaDraft, list: ListKey): readonly DraftItem<Fields>[] {
    return draft[list] as readonly DraftItem<Fields>[];
  }

  private setItems(list: ListKey, change: (items: DraftItem<Fields>[]) => DraftItem<Fields>[]) {
    this.draft.update((draft) => ({ ...draft, [list]: change([...this.items(draft, list)]) }));
    this.confirming.set(null);
  }

  private find(list: ListKey, id: number): DraftItem<Fields> | undefined {
    return this.items(this.draft(), list).find((item) => item.id === id);
  }

  /** Closes the open item, keeping its change; a new item left blank is dropped. */
  private closeCurrent(focusBack: boolean): void {
    const editing = this.editing();
    this.editing.set(null);
    if (!editing || editing.list === 'notes') return;
    const item = this.find(editing.list, editing.id);
    if (item && item.orig === null && isBlank(editing.list, item.value)) {
      this.drop(editing.list, item.id, focusBack);
    }
  }

  /** Takes a new item out of the draft; Add of its part gets the focus when the user's action had it. */
  private drop(list: ListKey, id: number, focusBack: boolean): void {
    this.setItems(list, (items) => items.filter((item) => item.id !== id));
    if (focusBack) {
      afterNextRender(
        () => {
          const part =
            list === 'hardRules' ? this.hardPart() : this.weightedParts()[list === 'plus' ? 0 : 1];
          part?.focusAdd();
        },
        { injector: this.injector },
      );
    }
  }

  protected open(list: ListKey, item: DraftItem<Fields>): void {
    if (this.isEditing(list, item)) return;
    this.closeCurrent(false);
    this.editing.set({ list, id: item.id, before: item.value, isNew: item.orig === null });
    this.message.set(null);
    this.confirming.set(null);
  }

  protected openNotes(): void {
    if (this.editing()?.list === 'notes') return;
    this.closeCurrent(false);
    this.editing.set({ list: 'notes', before: this.draft().notes });
    this.message.set(null);
    this.confirming.set(null);
  }

  protected close(focusBack: boolean): void {
    this.closeCurrent(focusBack);
  }

  /** `Esc`: the item gets back its fields from when it opened; a new item left blank then is dropped. */
  protected cancel(): void {
    const editing = this.editing();
    if (!editing) return;
    this.editing.set(null);
    if (editing.list === 'notes') {
      this.draft.update((draft) => ({ ...draft, notes: editing.before }));
      return;
    }
    if (editing.isNew && isBlank(editing.list, editing.before)) {
      this.drop(editing.list, editing.id, true);
      return;
    }
    this.setItems(editing.list, (items) =>
      items.map((item) => (item.id === editing.id ? { ...item, value: editing.before } : item)),
    );
  }

  /** Remove in the fields: a saved item stays struck through until the save, a new one is gone. */
  protected remove(): void {
    const editing = this.editing();
    if (!editing || editing.list === 'notes') return;
    this.editing.set(null);
    const item = this.find(editing.list, editing.id);
    if (!item) return;
    if (item.orig === null) {
      this.drop(editing.list, item.id, true);
      return;
    }
    this.setItems(editing.list, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: true } : it)),
    );
  }

  protected undo(list: ListKey, item: DraftItem<Fields>): void {
    this.setItems(list, (items) =>
      items.map((it) => (it.id === item.id ? { ...it, removed: false } : it)),
    );
  }

  /** Sets a field of the open item from its input; a weight takes the sign of its list. */
  protected set(field: string, event: Event): void {
    const editing = this.editing();
    if (!editing) return;
    const text = (event.target as HTMLInputElement | HTMLTextAreaElement).value;
    if (editing.list === 'notes') {
      this.draft.update((draft) => ({ ...draft, notes: text }));
      return;
    }
    const list = editing.list;
    const value =
      field === 'weight' && list !== 'hardRules' ? signedWeight(list, Number(text)) : text;
    this.setItems(list, (items) =>
      items.map((item) =>
        item.id === editing.id ? { ...item, value: { ...item.value, [field]: value } } : item,
      ),
    );
  }

  /** A press on the chip of a country in the open hard rule. */
  protected toggleCountry(name: string): void {
    const editing = this.editing();
    const code = this.countries().find((country) => country.name === name)?.code;
    if (!editing || editing.list !== 'hardRules' || !code) return;
    this.setItems('hardRules', (items) =>
      items.map((item) =>
        item.id === editing.id ? withCountryToggled(item as DraftItem<HardRuleFields>, code) : item,
      ),
    );
  }

  protected add(list: ListKey): void {
    this.closeCurrent(false);
    const draft = this.draft();
    const value: Fields =
      list === 'hardRules'
        ? { key: '', label: '', fail: '', unclear: '', pass: '', countries: [] }
        : {
            n: nextNumber(draft[list], this.usedNumbers()[list]),
            text: '',
            weight: list === 'plus' ? 1 : -1,
            label: '',
          };
    const item: DraftItem<Fields> = { id: newId(), value, orig: null, removed: false };
    this.setItems(list, (items) => [...items, item]);
    this.editing.set({ list, id: item.id, before: value, isNew: true });
    this.message.set(null);
  }

  protected useVersion(number: number): void {
    const version = this.history().find((v) => v.version === number);
    if (!version) return;
    const active = this.active();
    this.editing.set(null);
    this.draft.set(toDraft(version, active));
    this.base.set(version.version);
    this.confirming.set(null);
    this.message.set({
      kind: 'ok',
      text: active
        ? this.w().inDraftAgainst(version.version, active.version)
        : this.w().inDraft(version.version),
    });
  }

  /** Back to the active version; after a refused save that is read again. */
  protected discard(): void {
    this.editing.set(null);
    this.draft.set(toDraft(this.active()));
    this.base.set(this.active()?.version ?? null);
    this.confirming.set(null);
    this.message.set(null);
    if (this.conflict() !== null) {
      this.conflict.set(null);
      this.criteria.reload();
      this.versions.reload();
    }
    focusWhenRendered(this.injector, () => this.heading()?.nativeElement ?? null);
  }

  /** Reads the stored criteria and puts the user's unsaved changes back on top. */
  protected async reloadKeeping(): Promise<void> {
    let stored: CriteriaVersion;
    let versions: CriteriaVersion[];
    try {
      [stored, versions] = await Promise.all([
        this.api.readCriteria(),
        this.api.readCriteriaVersions(),
      ]);
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    this.closeCurrent(false);
    const before = this.usedNumbers();
    const mine = this.draft();
    this.criteria.value.set(stored);
    this.versions.value.set(versions);
    this.draft.set(rebaseCriteria(mine, stored, before, this.usedNumbers()));
    this.base.set(stored.version);
    this.conflict.set(null);
    const words = this.t().settings;
    this.say('ok', totalOf(this.changes()) > 0 ? words.rebased : words.alreadyStored);
  }

  private say(kind: 'ok' | 'error', text: string): void {
    this.message.set({ kind, text });
    focusWhenRendered(this.injector, () => this.note()?.nativeElement ?? null);
  }

  /**
   * Asks the server how many vacancies would go back, then waits for the user's choice. A change of weights and
   * labels only is saved at once: nothing goes back, the server scores the evaluated vacancies again.
   */
  protected async prepareSave(): Promise<void> {
    this.closeCurrent(false);
    this.message.set(null);
    this.conflict.set(null);
    if (onlyWeightsChanged(this.draft(), this.active())) {
      await this.save(true);
      return;
    }
    try {
      this.confirming.set((await this.api.reevaluation()).count);
      focusWhenRendered(this.injector, () => this.cancelSave()?.nativeElement ?? null);
    } catch (error) {
      this.message.set({ kind: 'error', text: problemMessage(error, this.t().problem) });
    }
  }

  /** Cancel of the question before a save: the focus goes back to the save button, which opened it. */
  protected closeQuestion(): void {
    this.confirming.set(null);
    afterNextRender(() => this.saveBar()?.focusSave(), { injector: this.injector });
  }

  protected async save(reevaluate: boolean): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.conflict.set(null);
    const weightsOnly = onlyWeightsChanged(this.draft(), this.active());
    try {
      const version = this.active()?.version ?? 0;
      const saved = await this.api.saveCriteria({ ...toBody(this.draft()), version }, reevaluate);
      this.confirming.set(null);
      this.criteria.value.set(saved.version);
      this.versions.reload();
      this.pipeline.reload();
      const w = this.w();
      const back = weightsOnly
        ? w.rescored(saved.rescored)
        : reevaluate
          ? w.reevaluated(saved.reevaluated)
          : w.stay;
      this.say('ok', `${w.savedAs(saved.version.version)}${back}`);
    } catch (error) {
      this.confirming.set(null);
      const text = problemMessage(error, this.t().problem);
      if (error instanceof HttpErrorResponse && error.status === 409) this.conflict.set(text);
      else this.say('error', text);
    } finally {
      this.saving.set(false);
    }
  }
}
