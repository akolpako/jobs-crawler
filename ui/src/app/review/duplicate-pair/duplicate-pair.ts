import { Component, input, output, inject } from '@angular/core';
import { VacancyLocation } from '../../api/place';
import { PlaceName } from '../../shared/place/place';
import { Similarity } from '../../shared/similarity/similarity';
import { I18n } from '../../i18n/i18n';
import { WriteControl } from '../../shared/writes';

/** One of the two postings: where and when it was found, and what it says. */
export interface Posting {
  /** Such as `jobs.ch, 11 Nov`. */
  readonly from: string;
  readonly role: string;
  /** `Hidden employer` when the posting hides it. */
  readonly company: string;
  readonly location: VacancyLocation;
  readonly url: string | null;
}

/**
 * Two postings that may be one vacancy, how much of the text they share and why the server found them alike, and the
 * user's call on them: Merge, Not a duplicate, or a look at both texts with Compare….
 */
@Component({
  selector: 'app-duplicate-pair',
  imports: [Similarity, PlaceName, WriteControl],
  template: `
    <div class="pair">
      @for (posting of postings(); track $index) {
        <div>
          <span class="from">{{ posting.from }}</span>
          @if (posting.url) {
            <a class="role" [href]="posting.url" target="_blank" rel="noopener noreferrer">{{
              posting.role
            }}</a>
          } @else {
            <b class="role">{{ posting.role }}</b>
          }
          <span class="where"
            >{{ posting.company }}<app-place [location]="posting.location" lead=", "
          /></span>
        </div>
      }
    </div>
    <app-similarity [similarity]="similarity()" [threshold]="threshold()" />
    @if (why() || decisionsHref()) {
      <p class="why-line">
        {{ why() }}
        @if (decisionsHref(); as href) {
          <a [href]="href" (click)="follow($event)">{{ t().review.allDecisions }}</a>
        }
      </p>
    }
    <div class="actions">
      <button type="button" class="btn primary" [appWrite]="busy()" (click)="merge.emit()">
        {{ t().review.actions.merge }}
      </button>
      <button type="button" class="btn" [appWrite]="busy()" (click)="notDuplicate.emit()">
        {{ t().review.actions.notDuplicate }}
      </button>
      <button type="button" class="btn" (click)="compare.emit()">
        {{ t().review.actions.compare }}
      </button>
    </div>
  `,
  styles: `
    :host {
      display: block;
    }
    .pair {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
      margin-bottom: 14px;
    }
    .pair > div {
      min-width: 0;
      padding: 10px 12px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel);
    }
    .from {
      display: block;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .role {
      display: block;
      overflow: hidden;
      color: inherit;
      font-weight: 500;
      text-decoration: none;
      white-space: nowrap;
      text-overflow: ellipsis;
    }
    a.role:hover {
      color: var(--accent-strong);
    }
    .where {
      display: block;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .why-line {
      margin: 12px 0 0;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .why-line a {
      color: inherit;
      text-decoration: none;
      border-bottom: 1px solid var(--line-strong);
    }
    .why-line a:hover {
      border-bottom-color: var(--accent);
      color: var(--accent-strong);
    }
    .actions {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      margin-top: 14px;
    }
    @media (max-width: 599px) {
      .pair {
        grid-template-columns: 1fr;
      }
    }
  `,
})
export class DuplicatePair {
  protected readonly t = inject(I18n).t;
  readonly postings = input.required<readonly [Posting, Posting]>();
  /** From 0 to 1. */
  readonly similarity = input.required<number>();
  /** From 0 to 1: `settings.dedupThreshold`, from which a pair merges on its own. */
  readonly threshold = input.required<number>();
  /** Why the server found the pair alike, in words; `null` while unknown. */
  readonly why = input<string | null>(null);
  /** The address of every decision on the pair; `null` for none. */
  readonly decisionsHref = input<string | null>(null);
  /** A request on the pair is in flight: Merge and Not a duplicate take no press. */
  readonly busy = input(false);
  readonly merge = output();
  readonly notDuplicate = output();
  readonly compare = output();
  /** A plain click on the link to the decisions: the page goes there without loading the app again. */
  readonly decisionsOpened = output();

  protected follow(event: MouseEvent): void {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey)
      return;
    event.preventDefault();
    this.decisionsOpened.emit();
  }
}
