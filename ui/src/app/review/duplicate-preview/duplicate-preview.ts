import { Component, computed, input, output } from '@angular/core';
import { DuplicateOriginal, ReviewRow } from '../../api/review';
import { VacancySource } from '../../api/vacancy';
import { CompanyAvatar } from '../../shared/company-avatar/company-avatar';
import { PlaceName } from '../../shared/place/place';
import { DuplicatePair, Posting } from '../duplicate-pair/duplicate-pair';
import { shortDay } from '../review-view';

type Named = (id: string) => string;

/** `jobs.ch, 13 Nov`: the first site of the posting and when it was posted. */
function from(sources: readonly VacancySource[], postedAt: string | null, names: Named): string {
  const site = sources[0] ? names(sources[0].source) : '';
  return postedAt ? `${site}, ${shortDay(postedAt)}` : site;
}

/** Either side of a pair as the pair widget shows it. */
export function posting(
  vacancy: Pick<
    ReviewRow | DuplicateOriginal,
    'role' | 'company' | 'city' | 'places' | 'remoteSpelling' | 'sources' | 'postedAt'
  >,
  names: Named,
): Posting {
  return {
    from: from(vacancy.sources, vacancy.postedAt, names),
    role: vacancy.role,
    company: vacancy.company ?? 'Hidden employer',
    location: vacancy,
    url: vacancy.sources[0]?.url ?? null,
  };
}

/**
 * The selected row of the possible duplicates: the earlier posting and this one side by side, how alike their texts
 * are, and Merge, Not a duplicate or Compare…. Buttons only, no keys. `compact` leaves out the head, inside an expanded row.
 */
@Component({
  selector: 'app-duplicate-preview',
  imports: [CompanyAvatar, DuplicatePair, PlaceName],
  template: `
    @if (!compact()) {
      <div class="pane-head">
        <app-company-avatar [name]="row().company" [size]="48" [logo]="logo()" />
        <div>
          <h3>{{ row().role }}</h3>
          <p>{{ row().company ?? 'Hidden employer' }}<app-place [location]="row()" lead=", " /></p>
        </div>
      </div>
    }
    @if (pair(); as postings) {
      <section>
        <h4>Two postings<small>the earlier one first; Split undoes a merge</small></h4>
        <app-duplicate-pair
          [postings]="postings"
          [similarity]="row().duplicate!.similarity"
          [threshold]="threshold()"
          [why]="why()"
          [decisionsHref]="decisionsHref()"
          (merge)="merge.emit()"
          (notDuplicate)="notDuplicate.emit()"
          (compare)="compare.emit()"
          (decisionsOpened)="decisionsOpened.emit()"
        />
      </section>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .pane-head {
      display: grid;
      grid-template-columns: 48px minmax(0, 1fr);
      column-gap: 14px;
      align-items: center;
    }
    h3 {
      margin: 0;
      font-size: var(--t-title);
      font-weight: 500;
      line-height: 1.25;
    }
    .pane-head p {
      margin: 0;
      color: var(--muted);
    }
    section {
      margin-top: 26px;
      max-width: 720px;
    }
    :host(.compact) section {
      margin-top: 4px;
    }
    h4 {
      margin: 0 0 10px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h4 small {
      margin-left: 6px;
      color: var(--faint);
      font-size: var(--t-meta);
      font-weight: 400;
    }
  `,
  host: { '[class.compact]': 'compact()' },
})
export class DuplicatePreview {
  /** A row of the possible duplicates, with its earlier vacancy. */
  readonly row = input.required<ReviewRow>();
  /** The company's logo; `null` for the initials. */
  readonly logo = input<string | null>(null);
  /** From 0 to 1: the similarity from which postings merge on their own. */
  readonly threshold = input.required<number>();
  readonly sourceNames = input<Readonly<Record<string, string>>>({});
  readonly compact = input(false);
  /** Why the server found the pair alike, in words; `null` while unknown. */
  readonly why = input<string | null>(null);
  /** The address of every decision on the pair; `null` for none. */
  readonly decisionsHref = input<string | null>(null);
  readonly merge = output();
  readonly notDuplicate = output();
  readonly compare = output();
  readonly decisionsOpened = output();

  protected readonly pair = computed<readonly [Posting, Posting] | null>(() => {
    const original = this.row().duplicate;
    if (!original) return null;
    const names: Named = (id) => this.sourceNames()[id] ?? id;
    return [posting(original, names), posting(this.row(), names)];
  });
}
