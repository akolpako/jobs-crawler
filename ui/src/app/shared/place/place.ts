import { Component, computed, inject, input, output } from '@angular/core';
import { VacancyLocation } from '../../api/place';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

/** Where a place is shown: a line of a list, or the fact of a vacancy. */
export type PlaceMode = 'row' | 'fact';

/**
 * Where a vacancy is: the name of the lowest place its city stands for and nothing above it (`Cham`), several places
 * `Bern, Luzern +1` with all names in the tooltip, `Remote`, a spelling the user gave no place as the site wrote it, in
 * plain text, or one not recognised yet, grey, italic and dotted (never colour alone). As a fact each name links to the place (`link` gives the address,
 * the click asks the page to go there through `opened`) and an unrecognised spelling carries a dashed "unrecognized".
 */
@Component({
  selector: 'app-place',
  imports: [Tip],
  template: `
    @let where = location();
    @if (lead() && (where.places.length > 0 || where.city)) {
      <span>{{ lead() }}</span>
    }
    @if (where.places.length > 0) {
      @if (mode() === 'fact') {
        @for (place of where.places; track place.id; let last = $last) {
          @if (link(); as address) {
            <a
              [href]="address(place.id)"
              [appTip]="t().shared.place.inPlaces(place.name)"
              (click)="follow($event, place.id)"
              >{{ place.name }}</a
            >
          } @else {
            <span [appTip]="place.path.join(' › ')" tipReach>{{ place.name }}</span>
          }
          @if (!last) {
            <span>, </span>
          }
        }
      } @else {
        <span [appTip]="names() === short() ? null : names()">{{ short() }}</span>
      }
    } @else if (where.remoteSpelling) {
      <span>{{ t().shared.place.remote }}</span>
    } @else if (where.noPlaceSpelling) {
      <span>{{ where.city }}</span>
    } @else if (where.city) {
      <span
        class="unrec"
        [appTip]="t().shared.place.unrecognizedHint"
        [tipReach]="mode() === 'fact'"
        >{{ where.city }}</span
      >
      @if (mode() === 'fact') {
        <span class="tag">{{ t().shared.place.unrecognized }}</span>
      }
    }
  `,
  styles: `
    :host {
      display: inline;
    }
    a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .unrec {
      color: var(--faint);
      font-style: italic;
      text-decoration: underline dotted 1px;
      text-underline-offset: 3px;
    }
    .tag {
      display: inline-block;
      margin-left: 4px;
      padding: 0 6px;
      border: 1px dashed var(--line-strong);
      border-radius: var(--r-s);
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      font-style: normal;
      line-height: 18px;
      vertical-align: 1px;
    }
  `,
})
export class PlaceName {
  protected readonly t = inject(I18n).t;
  readonly location = input.required<VacancyLocation>();
  readonly mode = input<PlaceMode>('row');
  /** Text before the place, such as `, ` after the company; nothing without a place to show. */
  readonly lead = input('');
  /** The address of a place in Settings → Places; without it a fact names its places as text. */
  readonly link = input<((placeId: string) => string) | null>(null);

  /** A place of a fact was clicked to be opened; a click with a modifier key is left to the browser. */
  readonly opened = output<string>();

  protected readonly names = computed(() =>
    this.location()
      .places.map((place) => place.name)
      .join(', '),
  );
  /** Two names and how many more: `Bern, Luzern +1`. */
  protected readonly short = computed(() => {
    const places = this.location().places;
    const shown = places
      .slice(0, 2)
      .map((place) => place.name)
      .join(', ');
    return places.length > 2 ? `${shown} +${places.length - 2}` : shown;
  });

  protected follow(event: MouseEvent, placeId: string): void {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey)
      return;
    event.preventDefault();
    this.opened.emit(placeId);
  }
}
