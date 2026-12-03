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
  signal,
} from '@angular/core';
import { Router } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { Place, PlaceQuery, Spelling, SpellingMark } from '../api/place';
import { problemMessage } from '../api/problem';
import { PipelineStore } from '../pipeline/pipeline-store';
import { Confirmation } from '../shared/confirm/confirmation';
import { EmptyState } from '../shared/empty-state/empty-state';
import { IconButton } from '../shared/icon-button/icon-button';
import { PlaceChoice, PlaceDialog, PlaceToStore } from '../shared/place-dialog/place-dialog';
import { placeOptions } from '../shared/place-dialog/place-options';
import { PlaceList } from './place-list/place-list';
import {
  countryGroups,
  deleteQuestion,
  DuplicatePair,
  duplicatePairs,
  lineOf,
  mergeTargets,
  moveTargets,
  PlaceLine,
  placeLines,
  SpellingLine,
  spellingRemovalQuestion,
  UnrecognisedRow,
  unrecognisedRows,
} from './places-view';

/** The open place dialog and what its answer is for. */
type Dialog =
  | { readonly kind: 'mark'; readonly row: UnrecognisedRow }
  | { readonly kind: 'add' }
  | { readonly kind: 'move'; readonly line: PlaceLine }
  | { readonly kind: 'merge'; readonly line: PlaceLine };

const NOTHING: PlaceChoice = { placeIds: [], remote: false };
const NO_QUERY: PlaceQuery = { text: '', kinds: [] };
/** How often the page asks the server while the towns of a country download. */
const POLL_MS = 3000;

/**
 * Settings → Places: the places that look like another one (merge them, or say they differ), the spellings the
 * agent could not mark (a pencil opens the place dialog, whose Save marks all vacancies of the spelling at once),
 * and All places by country with the file of each country's towns, the spellings of the open place and Rename,
 * Move…, Merge into… and Delete. Nothing is a draft: every action is stored at once. A change of a place carries the
 * version read; a 409 reads the places again and says so. While the towns of a country download, the page asks the
 * server every few seconds. The open place is in the query (`?place=`), so the facts of a vacancy link to it; a
 * place the page opens with is brought into view, one opened by a click stays where it is.
 */
@Component({
  selector: 'app-places-page',
  imports: [PlaceDialog, PlaceList, IconButton, EmptyState],
  templateUrl: './places-page.html',
  styleUrl: './places-page.css',
})
export class PlacesPage {
  private readonly api = inject(JobsApi);
  private readonly router = inject(Router);
  private readonly pipeline = inject(PipelineStore);
  private readonly confirmation = inject(Confirmation);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** The open place from the query. */
  readonly place = input<string>();

  protected readonly places = this.api.places();
  /** Read once: a spelling marked in this visit keeps its row. */
  protected readonly waiting = this.api.unresolvedSpellings();
  private readonly marked = signal<Readonly<Record<string, Spelling>>>({});

  protected readonly loadError = computed(() => {
    const error = this.places.error() ?? this.waiting.error();
    return error ? problemMessage(error) : null;
  });
  private readonly entries = computed(() =>
    this.places.hasValue() ? this.places.value().places : [],
  );

  protected readonly pairs = computed(() => duplicatePairs(this.entries()));
  protected readonly rows = computed(() =>
    unrecognisedRows(this.waiting.value(), this.marked(), this.entries()),
  );
  protected readonly notSet = computed(
    () => this.rows().filter((row) => row.places.length === 0).length,
  );

  protected readonly search = signal('');
  private readonly allLines = computed(() => placeLines(this.entries()));
  protected readonly groups = computed(() => countryGroups(this.allLines(), this.search()));
  protected readonly total = computed(() => this.allLines().length);
  protected readonly open = computed(() => lineOf(this.allLines(), this.place()));
  protected readonly empty = computed(
    () => this.entries().length === 0 && this.rows().length === 0,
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
  protected readonly dialog = signal<Dialog | null>(null);
  protected readonly dialogTitle = computed(() => {
    const dialog = this.dialog();
    switch (dialog?.kind) {
      case 'mark':
        return `Place of “${dialog.row.raw}”`;
      case 'move':
        return `Move ${dialog.line.place.name} into…`;
      case 'merge':
        return `Merge ${dialog.line.place.name} into…`;
      default:
        return 'Add a place';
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
  protected readonly chosen = signal<PlaceChoice>(NOTHING);
  protected readonly dialogError = signal<string | null>(null);

  protected readonly busy = signal(false);
  protected readonly renaming = signal(false);
  /** Why the last action on a pair of look-alikes failed. */
  protected readonly pairError = signal<string | null>(null);
  /** Why the last action on the open place failed. */
  protected readonly placeError = signal<string | null>(null);

  constructor() {
    effect((onCleanup) => {
      if (!this.downloading()) return;
      const timer = setInterval(() => this.places.reload(), POLL_MS);
      onCleanup(() => clearInterval(timer));
    });
    let revealed = false;
    effect(() => {
      if (revealed || !this.places.hasValue()) return;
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
    this.openDialog({ kind: 'mark', row }, { placeIds: row.placeIds, remote: row.remote });
  }

  protected add(): void {
    this.openDialog({ kind: 'add' }, NOTHING);
  }

  protected move(): void {
    const line = this.open();
    if (line) this.openDialog({ kind: 'move', line }, NOTHING);
  }

  protected mergeInto(): void {
    const line = this.open();
    if (line) this.openDialog({ kind: 'merge', line }, NOTHING);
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

  /** Save in the dialog of a spelling: all its vacancies get the places at once. */
  protected async saveMark(choice: PlaceChoice): Promise<void> {
    const dialog = this.dialog();
    if (dialog?.kind !== 'mark') return;
    const key = dialog.row.key;
    const mark: SpellingMark = choice.remote
      ? { key, remote: true }
      : { key, paths: choice.placeIds.map((id) => [{ id }]) };
    await this.inDialog(async () => {
      const spelling = await this.api.markSpelling(mark);
      this.marked.update((marked) => ({ ...marked, [key]: spelling }));
      this.dialog.set(null);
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
          placeIds: placeIds.includes(created.id) ? placeIds : [...placeIds, created.id],
          remote: false,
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
      title: `Merge ${line.place.name} into ${into.name}?`,
      text: `${line.place.name} will be removed. Its vacancies, its spellings, the source locations linked to it and the places in it move to ${into.name}. This cannot be taken back.`,
      confirm: 'Merge',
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
      ...deleteQuestion(line, this.entries()),
      confirm: 'Delete',
    });
    if (!agreed) return;
    await this.onPlace(async () => {
      await this.api.deletePlace(line.id, line.place.version);
      this.show(null);
      this.message.set(`Deleted ${line.place.name}.`);
    });
  }

  /** Update or Retry of the towns of a country. */
  protected async downloadTowns(id: string): Promise<void> {
    await this.onPlace(() => this.api.downloadTowns(id));
  }

  protected async removeSpelling(spelling: SpellingLine): Promise<void> {
    const agreed = await this.confirmation.ask(spellingRemovalQuestion(spelling.raw));
    if (!agreed) return;
    await this.onPlace(() => this.api.unmarkSpelling(spelling.key));
  }

  protected async mergePair(pair: DuplicatePair): Promise<void> {
    const agreed = await this.confirmation.ask({
      title: `Merge ${pair.fresh.place.name} into ${pair.oldName}?`,
      text: `${pair.fresh.place.name}${pair.freshWords ? ` ${pair.freshWords}` : ''} will be removed. Its vacancies, its spellings, the source locations linked to it and the places in it move to ${pair.oldName}. This cannot be taken back.`,
      confirm: 'Merge',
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
    this.pairError.set(null);
    this.placeError.set(null);
    this.dialogError.set(null);
    this.busy.set(true);
    try {
      await action();
    } catch (error) {
      const stale = error instanceof HttpErrorResponse && error.status === 409;
      problem.set(
        stale
          ? `${problemMessage(error)}. The page shows the places as stored now; make your change again.`
          : problemMessage(error),
      );
    } finally {
      this.busy.set(false);
      this.places.reload();
      this.pipeline.reload();
    }
  }
}
