import { Component, input, output } from '@angular/core';
import { VacancyLocation } from '../../api/place';
import { Pill, PillTone } from '../../shared/pill/pill';
import { PlaceName } from '../../shared/place/place';
import { SiteBadge } from '../../shared/site-badge/site-badge';
import { RowSite } from '../duplicate-list/duplicate-list';

/** One posting of a pair as the pane shows it. */
export interface PostingView {
  readonly id: string;
  readonly site: RowSite;
  /** `13 Nov`. */
  readonly date: string;
  /** `earlier`, `later`, `merged into the earlier`. */
  readonly label: string;
  readonly role: string;
  readonly company: string;
  readonly location: VacancyLocation;
  readonly status: string;
  readonly tone: PillTone;
  /** The address of the vacancy. */
  readonly href: string;
}

/** A posting of a pair in a box: site and date, its role as a link to the vacancy, company, place and status. */
@Component({
  selector: 'app-posting-box',
  imports: [Pill, PlaceName, SiteBadge],
  template: `
    @let p = posting();
    <span class="head"
      ><app-site-badge [name]="p.site.name" [letter]="p.site.letter" [color]="p.site.color" />{{
        p.site.name
      }}, {{ p.date }} · {{ p.label }}</span
    >
    <a class="role" [href]="p.href" (click)="follow($event)">{{ p.role }}</a>
    <span class="where">{{ p.company }} · <app-place [location]="p.location" /></span>
    <app-pill [text]="p.status" [tone]="p.tone" />
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
      padding: 10px 12px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      font-size: var(--t-body);
    }
    .head {
      display: flex;
      align-items: center;
      gap: 8px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .role {
      display: block;
      margin-top: 4px;
      color: inherit;
      font-size: var(--t-body);
      font-weight: 500;
      text-decoration: none;
    }
    .role:hover {
      color: var(--accent-strong);
    }
    .where {
      display: block;
      color: var(--muted);
    }
    app-pill {
      margin-top: 6px;
    }
  `,
})
export class PostingBox {
  readonly posting = input.required<PostingView>();
  /** A plain click on the role asks the page to open the vacancy, so the app does not load again. */
  readonly opened = output<string>();

  protected follow(event: MouseEvent): void {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey)
      return;
    event.preventDefault();
    this.opened.emit(this.posting().id);
  }
}
