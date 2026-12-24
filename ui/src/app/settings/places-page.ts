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
  WritableSignal,
} from '@angular/core';
import { Router } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { Place, PlaceQuery, Spelling, SpellingCount, SpellingMark } from '../api/place';
import { problemMessage } from '../api/problem';
import { failedReads } from '../api/failed-reads';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { IconButton } from '../shared/icon-button/icon-button';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Tip } from '../shared/tip/tip';
import {
  NOTHING_CHOSEN,
  PlaceChoice,
  PlaceDialog,
  PlaceToStore,
} from '../shared/place-dialog/place-dialog';
import { placeOptions } from '../shared/place-dialog/place-options';
import { inCountryNames } from '../shared/place/country-names';
import { PlaceList } from './place-list/place-list';
import {
  countryGroups,
  deleteQuestion,
  keepingMarked,
  DuplicatePair,
  duplicatePairs,
  lineOf,
  mergeTargets,
  moveTargets,
  NoPlaceRow,
  noPlaceRows,
  PlaceLine,
  placeLines,
  SpellingLine,
  spellingRemovalQuestion,
  SpellingRow,
  UnrecognisedRow,
  unrecognisedRows,
  PlaceWords,
} from './places-view';
import { I18n } from '../i18n/i18n';
import { WriteControl } from '../shared/writes';

/** The open place dialog and what its answer is for. */
type Dialog =
  | { readonly kind: 'mark'; readonly row: SpellingRow }
  | { readonly kind: 'add' }
  | { readonly kind: 'move'; readonly line: PlaceLine }
  | { readonly kind: 'merge'; readonly line: PlaceLine };

const NO_QUERY: PlaceQuery = { text: '', kinds: [] };
/** How often the page asks the server while the towns of a country download. */
const POLL_MS = 3000;

/**
 * Settings → Places: the places that look like another one (merge them, or say they differ), the spellings the
 * agent could not mark (a pencil opens the place dialog, whose Save marks all vacancies of the spelling at once),
 * those the user gave no place (the same pencil, or a bin that takes the decision off), and All places by country with the file of each country's towns, the spellings of the open place and Rename,
 * Move…, Merge into… and Delete. Nothing is a draft: every action is stored at once. A change of a place carries the
 * version read; a 409 reads the places again and says so. While the towns of a country download, the page asks the
 * server every few seconds. The open place is in the query (`?place=`), so the facts of a vacancy link to it; a
 * place the page opens with is brought into view, one opened by a click stays where it is.
 */
@Component({
  selector: 'app-places-page',
  imports: [PlaceDialog, PlaceList, IconButton, EmptyState, LoadProblem, Tip, WriteControl],
  templateUrl: './places-page.html',
  styleUrl: './places-page.css',
})
export class PlacesPage {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);
  private readonly injector = inject(Injector);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly formats = this.i18n.formats;
  protected readonly w = computed(() => this.t().settings.places);
  private readonly words = computed<PlaceWords>(() => ({
    w: this.w(),
    formats: this.i18n.formats(),
  }));
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** The open place from the query. */
  readonly place = input<string>();

  protected readonly places = this.api.places();
  /** Read again only when a spelling comes or goes; one given a place in this visit keeps its row. */
  protected readonly waiting = this.api.unresolvedSpellings();
  private readonly marked = signal<Readonly<Record<string, Spelling>>>({});
  private readonly listed = linkedSignal<SpellingCount[], SpellingCount[]>({
    source: () => (this.waiting.hasValue() ? this.waiting.value() : []),
    computation: (fresh, previous) =>
      keepingMarked(fresh, previous?.value ?? [], untracked(this.marked)),
  });

  protected readonly withoutPlace = this.api.noPlaceSpellings();
  /** The spellings given no place; one decided or taken back here changes the list before it is read again. */
  private readonly decided = linkedSignal<SpellingCount[], SpellingCount[]>({
    source: () => (this.withoutPlace.hasValue() ? this.withoutPlace.value() : []),
    computation: (fresh, previous) => keepingMarked(fresh, previous?.value ?? [], {}),
  });

  protected readonly failed = failedReads(
    () => this.t().problem,
    () => [this.places, this.waiting, this.withoutPlace],
  );
  /** The page shows its sections once all reads answered, so nothing moves in after them. */
  protected readonly shown = computed(() => this.places.hasValue() && this.answered());
  /** Whether the spellings were read once: reading them again keeps the page. */
  private readonly answered = linkedSignal<boolean, boolean>({
    source: () => !this.waiting.isLoading() && !this.withoutPlace.isLoading(),
    computation: (read, previous) => read || (previous?.value ?? false),
  });
  private readonly entries = computed(() =>
    this.places.hasValue() ? inCountryNames(this.places.value().places, this.i18n.formats()) : [],
  );

  protected readonly pairs = computed(() => duplicatePairs(this.w(), this.entries()));
  protected readonly rows = computed(() =>
    unrecognisedRows(this.w(), this.listed(), this.marked(), this.entries()),
  );
  protected readonly noPlace = computed(() => noPlaceRows(this.w(), this.decided()));
  protected readonly notSet = computed(
    () => this.rows().filter((row) => row.places.length === 0).length,
  );

  protected readonly search = signal('');
  private readonly allLines = computed(() => placeLines(this.words(), this.entries()));
  protected readonly groups = computed(() => countryGroups(this.allLines(), this.search()));
  protected readonly total = computed(() => this.allLines().length);
  protected readonly open = computed(() => lineOf(this.allLines(), this.place()));
  protected readonly empty = computed(
    () => this.entries().length === 0 && this.rows().length === 0 && this.noPlace().length === 0,
  );
  /** What the last add or delete did: "Added Mägenwil and, above it, Aargau (CH-AG)." */
  protected readonly message = signal<string | null>(null);
  private readonly downloading = computed(() =>
    this.entries().some((entry) => entry.towns?.state === 'loading'),
  );

  protected readonly options = computed(() => placeOptions(this.entries()));
  protected readonly query = signal<PlaceQuery>(NO_QUERY);
  protected readonly found = this.api.searchPlaces(() => this.query());
  protected readonly foundValue = computed(() =>
    this.found.hasValue() ? this.found.value() : null,
  );
  protected readonly searchFailed = computed(() => this.found.error() !== undefined);
  protected readonly dialog = signal<Dialog | null>(null);
  protected readonly dialogTitle = computed(() => {
    const dialog = this.dialog();
    switch (dialog?.kind) {
      case 'mark':
        return this.w().dialog.mark(dialog.row.raw);
      case 'move':
        return this.w().dialog.move(dialog.line.place.name);
      case 'merge':
        return this.w().dialog.merge(dialog.line.place.name);
      default:
        return this.w().addPlace;
    }
  });
  protected readonly dialogOptions = computed(() => {
    const dialog = this.dialog();
    switch (dialog?.kind) {
      case 'move':
        return moveTargets(dialog.line, this.entries());
      case 'merge':
        return mergeTargets(dialog.line, this.entries());
      default:
        return this.options();
    }
  });
  protected readonly chosen = signal<PlaceChoice>(NOTHING_CHOSEN);
  protected readonly dialogError = signal<string | null>(null);

  protected readonly busy = signal(false);
  protected readonly renaming = signal(false);
  /** Why the last action on a pair of look-alikes failed. */
  protected readonly pairError = signal<string | null>(null);
  /** Why the last decision taken off a spelling failed. */
  protected readonly noPlaceError = signal<string | null>(null);
  /** Why the last action on the open place failed. */
  protected readonly placeError = signal<string | null>(null);
  /**
   * Set by a change: the places are read again once no read is open. A reload asked for while a read is open is
   * dropped by the resource, and that read may have left before the change was stored.
   */
  private readonly outdated = signal(false);
  /** Set when a spelling comes or goes: the unrecognised ones are read again once no read of them is open. */
  private readonly unlisted = signal(false);
  /** The same for the spellings given no place. */
  private readonly undecided = signal(false);

  constructor() {
    effect((onCleanup) => {
      if (!this.downloading()) return;
      const timer = setInterval(() => this.places.reload(), POLL_MS);
      onCleanup(() => clearInterval(timer));
    });
    effect(() => {
      if (!this.outdated() || this.places.isLoading()) return;
      this.outdated.set(false);
      this.places.reload();
    });
    effect(() => {
      if (!this.unlisted() || this.waiting.isLoading()) return;
      this.unlisted.set(false);
      this.waiting.reload();
    });
    effect(() => {
      if (!this.undecided() || this.withoutPlace.isLoading()) return;
      this.undecided.set(false);
      this.withoutPlace.reload();
    });
    let revealed = false;
    effect(() => {
      if (revealed || !this.shown()) return;
      revealed = true;
      if (!this.open()) return;
      afterNextRender(
        () => {
          const line = this.host.nativeElement.querySelector('.prow.is-current');
          if (line && typeof line.scrollIntoView === 'function') {
            line.scrollIntoView({ block: 'center' });
          }
        },
        { injector: this.injector },
      );
    });
  }

  protected toggle(id: string): void {
    this.show(this.open()?.id === id ? null : id);
  }

  private show(id: string | null): void {
    this.renaming.set(false);
    this.message.set(null);
    this.placeError.set(null);
    void this.router.navigate([], { queryParams: { place: id }, queryParamsHandling: 'merge' });
  }

  protected setSearch(event: Event): void {
    this.search.set((event.target as HTMLInputElement).value);
  }

  protected mark(row: UnrecognisedRow): void {
    this.openDialog(
      { kind: 'mark', row },
      { ...NOTHING_CHOSEN, placeIds: row.placeIds, remote: row.remote },
    );
  }

  protected changeNoPlace(row: NoPlaceRow): void {
    this.openDialog({ kind: 'mark', row }, { ...NOTHING_CHOSEN, noPlace: true });
  }

  protected add(): void {
    this.openDialog({ kind: 'add' }, NOTHING_CHOSEN);
  }

  protected move(): void {
    const line = this.open();
    if (line) this.openDialog({ kind: 'move', line }, NOTHING_CHOSEN);
  }

  protected mergeInto(): void {
    const line = this.open();
    if (line) this.openDialog({ kind: 'merge', line }, NOTHING_CHOSEN);
  }

  private openDialog(dialog: Dialog, chosen: PlaceChoice): void {
    this.chosen.set(chosen);
    this.query.set(NO_QUERY);
    this.dialogError.set(null);
    this.dialog.set(dialog);
  }

  protected closeDialog(): void {
    this.dialog.set(null);
  }

  /** Save in the dialog of a spelling: all its vacancies get the places, or none, at once. */
  protected async saveMark(choice: PlaceChoice): Promise<void> {
    const dialog = this.dialog();
    if (dialog?.kind !== 'mark') return;
    const key = dialog.row.key;
    await this.inDialog(async () => {
      const spelling = await this.api.markSpelling(markOf(key, choice));
      this.dialog.set(null);
      if (choice.noPlace) {
        this.leaves(key, this.rows(), this.listed, this.decided, spelling);
        return;
      }
      this.marked.update((marked) => ({ ...marked, [key]: spelling }));
      if (this.decided().some((entry) => entry.spelling.key === key)) {
        this.leaves(key, this.noPlace(), this.decided);
      }
    });
  }

  /**
   * A place the dialog asks to store with what stands above it: a spelling gets it ticked, All places opens its
   * line and says what was added.
   */
  protected async store(place: PlaceToStore): Promise<void> {
    const dialog = this.dialog();
    await this.inDialog(async () => {
      const created = await this.api.createPlace(place.path);
      if (dialog?.kind === 'mark') {
        this.chosen.update(({ placeIds }) => ({
          ...NOTHING_CHOSEN,
          placeIds: placeIds.includes(created.id) ? placeIds : [...placeIds, created.id],
        }));
        return;
      }
      this.dialog.set(null);
      this.search.set('');
      this.show(created.id);
      this.message.set(place.added);
    });
  }

  /** A place picked in the dialog of Move… or Merge into…, or one there is in the dialog of Add a place. */
  protected async pick(id: string): Promise<void> {
    const dialog = this.dialog();
    this.dialog.set(null);
    if (dialog?.kind === 'add') {
      this.search.set('');
      this.show(id);
    }
    if (dialog?.kind === 'move') {
      const { place } = dialog.line;
      await this.onPlace(() =>
        this.api.changePlace(place.id, { parentId: id, version: place.version }),
      );
    }
    if (dialog?.kind === 'merge') {
      const target = this.entries().find((entry) => entry.place.id === id);
      if (target) await this.mergeLine(dialog.line, target.place);
    }
  }

  private async mergeLine(line: PlaceLine, into: Place): Promise<void> {
    const agreed = await this.confirmation.ask({
      title: this.w().merge.title(line.place.name, into.name),
      text: this.w().merge.text(line.place.name, into.name),
      confirm: this.w().merge.confirm,
    });
    if (!agreed) return;
    await this.onPlace(async () => {
      await this.api.mergePlace(into.id, line.id);
      this.show(into.id);
    });
  }

  /** Save of Rename: one request; the server renames a city and the region of its name together. */
  protected async rename(name: string): Promise<void> {
    const line = this.open();
    if (!line) return;
    await this.onPlace(async () => {
      await this.api.changePlace(line.id, { name, version: line.place.version });
      this.renaming.set(false);
    });
  }

  /** Delete of a place nothing holds, after the question; a line above the list says it is gone. */
  protected async remove(): Promise<void> {
    const line = this.open();
    if (!line) return;
    const agreed = await this.confirmation.ask({
      ...deleteQuestion(this.words(), line, this.entries()),
      confirm: this.w().delete.confirm,
    });
    if (!agreed) return;
    await this.onPlace(async () => {
      await this.api.deletePlace(line.id, line.place.version);
      this.show(null);
      this.message.set(this.w().deleted(line.place.name));
    });
  }

  /** Update or Retry of the towns of a country. */
  protected async downloadTowns(id: string): Promise<void> {
    await this.onPlace(() => this.api.downloadTowns(id));
  }

  protected async removeSpelling(spelling: SpellingLine): Promise<void> {
    const agreed = await this.confirmation.ask(spellingRemovalQuestion(this.w(), spelling.raw));
    if (!agreed) return;
    await this.onPlace(async () => {
      await this.api.unmarkSpelling(spelling.key);
      this.unmark(spelling.key);
      this.unlisted.set(true);
    });
  }

  /** The bin of a spelling given no place: it waits for a place again, which marking it anew takes back. */
  protected async takeOffNoPlace(row: NoPlaceRow): Promise<void> {
    await this.act(this.noPlaceError, async () => {
      const spelling = await this.api.unmarkSpelling(row.key);
      this.leaves(row.key, this.noPlace(), this.decided, this.listed, spelling);
    });
  }

  private unmark(key: string): void {
    this.marked.update((marked) => {
      const rest = { ...marked };
      delete rest[key];
      return rest;
    });
  }

  /**
   * A spelling leaves the list `from`, for the end of `to` when that is given, and both are read again. The focus goes
   * to the row after it, or before it for the last one, or to the spelling itself where it is now.
   */
  private leaves(
    key: string,
    rows: readonly SpellingRow[],
    from: WritableSignal<SpellingCount[]>,
    to?: WritableSignal<SpellingCount[]>,
    spelling?: Spelling,
  ): void {
    const at = rows.findIndex((row) => row.key === key);
    const near = rows[at + 1] ?? rows[at - 1];
    const entry = from().find((it) => it.spelling.key === key);
    from.update((list) => list.filter((it) => it !== entry));
    if (to && entry && spelling) {
      this.unmark(key);
      to.update((list) => [...list, { ...entry, spelling }]);
    }
    this.unlisted.set(true);
    this.undecided.set(true);
    this.keepFocus(near?.key ?? key);
  }

  /** The button that had the focus is gone with its row: the focus goes to the row of `key`, else to Add a place. */
  private keepFocus(key: string): void {
    afterNextRender(
      () => {
        const host = this.host.nativeElement;
        const { activeElement, body } = host.ownerDocument;
        if (activeElement !== body && activeElement !== null) return;
        const row = [...host.querySelectorAll<HTMLElement>('.uline')].find(
          (line) => line.dataset['key'] === key,
        );
        (row ?? host).querySelector<HTMLElement>(row ? 'button' : '.add')?.focus();
      },
      { injector: this.injector },
    );
  }

  protected async mergePair(pair: DuplicatePair): Promise<void> {
    const agreed = await this.confirmation.ask({
      title: this.w().merge.title(pair.fresh.place.name, pair.oldName),
      text: this.w().merge.text(
        pair.freshWords ? `${pair.fresh.place.name} ${pair.freshWords}` : pair.fresh.place.name,
        pair.oldName,
      ),
      confirm: this.w().merge.confirm,
    });
    if (!agreed) return;
    await this.act(this.pairError, () =>
      this.api.mergePlace(pair.old.place.id, pair.fresh.place.id),
    );
  }

  protected async different(pair: DuplicatePair): Promise<void> {
    const { id, version } = pair.fresh.place;
    await this.act(this.pairError, () => this.api.changePlace(id, { distinct: true, version }));
  }

  private onPlace(action: () => Promise<unknown>): Promise<void> {
    return this.act(this.placeError, action);
  }

  private inDialog(action: () => Promise<unknown>): Promise<void> {
    return this.act(this.dialogError, action);
  }

  /**
   * Runs a change and reads the places and the counts of the app again. A refusal goes to `problem`; after a 409
   * the page shows the places as stored now, so the same change can be made again on them.
   */
  private async act(
    problem: { set(value: string | null): void },
    action: () => Promise<unknown>,
  ): Promise<void> {
    if (this.busy()) return;
    this.pairError.set(null);
    this.placeError.set(null);
    this.noPlaceError.set(null);
    this.dialogError.set(null);
    this.busy.set(true);
    try {
      await action();
    } catch (error) {
      const stale = error instanceof HttpErrorResponse && error.status === 409;
      problem.set(
        stale
          ? this.w().stale(problemMessage(error, this.t().problem))
          : problemMessage(error, this.t().problem),
      );
    } finally {
      this.busy.set(false);
      this.outdated.set(true);
      this.pipeline.reload();
    }
  }
}

function markOf(key: string, { placeIds, remote, noPlace }: PlaceChoice): SpellingMark {
  if (noPlace) return { key, noPlace };
  return remote ? { key, remote } : { key, paths: placeIds.map((id) => [{ id }]) };
}
