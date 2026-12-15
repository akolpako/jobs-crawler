import {
  afterRenderEffect,
  Component,
  computed,
  ElementRef,
  inject,
  input,
  model,
  output,
  signal,
} from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { PlaceKind } from '../../api/place';
import { NgTemplateOutlet } from '@angular/common';
import { IconButton } from '../../shared/icon-button/icon-button';
import { Tip } from '../../shared/tip/tip';
import { WriteControl } from '../../shared/writes';
import { StatusIcon } from '../../shared/status-icon/status-icon';
import { CountryGroup, PlaceLine, SpellingLine } from '../places-view';

/**
 * All places by country: the line of a country heads its places (name, "country", code and where the file of its
 * towns stands, with Update or Retry), under it its places one flat list by name with their kind, the place they
 * stand in and the code. A click on a line asks to open it (`toggled`); the open one shows under its line what it
 * stands in, who created it, its spellings with a bin each, and Rename, Move…, Merge into… and Delete; a country
 * has Delete alone. Delete is inactive while something holds the place; a press then says what. Rename turns the
 * head of the details into the field of the name in place; a code is shown and not edited. The widget changes
 * nothing itself: the page does, sets `renaming` back and says what failed in `problem`.
 */
@Component({
  selector: 'app-place-list',
  imports: [IconButton, StatusIcon, NgTemplateOutlet, Tip, WriteControl],
  templateUrl: './place-list.html',
  styleUrl: './place-list.css',
})
export class PlaceList {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.places);

  protected kindName(kind: PlaceKind): string {
    return this.w().kinds[kind];
  }

  readonly groups = input.required<readonly CountryGroup[]>();
  /** The id of the open line; `null` for none. */
  readonly openId = input<string | null>(null);
  /** A request of the page is on its way: the actions wait. */
  readonly busy = input(false);
  /** Why the last action on the open place failed; `null` for none. */
  readonly problem = input<string | null>(null);
  readonly emptyText = input('');
  /** Whether the head of the open place is its field; the page sets it back after the save. */
  readonly renaming = model(false);

  /** A click on a line: the page opens it, or closes the open one. */
  readonly toggled = output<string>();
  /** Save in the field of Rename, with the new name. */
  readonly renamed = output<string>();
  readonly move = output<void>();
  readonly merge = output<void>();
  /** Delete of a place nothing holds. */
  readonly remove = output<void>();
  readonly removeSpelling = output<SpellingLine>();
  /** Update or Retry of the towns of a country, by its id. */
  readonly towns = output<string>();

  protected readonly name = signal('');
  /** The place whose Delete was pressed while something holds it: a line says what. */
  protected readonly whyNot = signal<string | null>(null);

  constructor() {
    let fields = false;
    afterRenderEffect(() => {
      const renaming = this.renaming();
      if (renaming === fields) return;
      fields = renaming;
      this.host.nativeElement
        .querySelector<HTMLElement>(renaming ? '.edit .f' : '.is-current .open')
        ?.focus();
    });
  }

  protected toggle(id: string): void {
    this.whyNot.set(null);
    this.toggled.emit(id);
  }

  protected startRenaming(line: PlaceLine): void {
    this.name.set(line.place.name);
    this.renaming.set(true);
  }

  protected rename(line: PlaceLine): void {
    const name = this.name().trim();
    if (name && name !== line.place.name) this.renamed.emit(name);
  }

  protected askToDelete(line: PlaceLine): void {
    if (line.holds) {
      this.whyNot.set(line.id);
      return;
    }
    this.remove.emit();
  }

  protected updateTowns(id: string): void {
    this.towns.emit(id);
  }
}
