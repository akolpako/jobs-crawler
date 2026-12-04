import { Component, computed, inject, input, output, viewChild } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { Related } from '../api/duplicate';
import { SiteMarks } from '../shared/compare/compare';
import { RelatedMenu } from '../shared/related-menu/related-menu';
import { similarItems } from './similar-items';

/** The sites of `GET /api/sources` by id, for the badges. */
export function siteMarks(
  sources: readonly { id: string; badge: { name: string; letter: string; color: string } | null }[],
): SiteMarks {
  return Object.fromEntries(
    sources.map((source) => [
      source.id,
      {
        name: source.badge?.name ?? source.id,
        letter: source.badge?.letter ?? null,
        color: source.badge?.color ?? null,
      },
    ]),
  );
}

/**
 * "N similar ▾" of one vacancy: its group in the menu of similar postings; nothing without similar postings. `open`
 * is the `r` key of a page.
 */
@Component({
  selector: 'app-similar',
  imports: [RelatedMenu],
  template: `
    @if (items().length > 1) {
      <app-related-menu
        [items]="items()"
        (opened)="opened.emit($event)"
        (compared)="compared.emit($event)"
      />
    }
  `,
  host: { '[class.empty]': 'items().length < 2' },
  styles: `
    :host(.empty) {
      display: none;
    }
  `,
})
export class Similar {
  readonly vacancyId = input.required<string>();
  /** The group as read; `null` while it loads. A group read for another vacancy is not shown. */
  readonly related = input.required<Related | null>();
  readonly sites = input<SiteMarks>({});
  /** A vacancy of the group to open. */
  readonly opened = output<string>();
  /** A vacancy of the group to compare with this one. */
  readonly compared = output<string>();

  private readonly menu = viewChild(RelatedMenu);
  private readonly i18n = inject(I18n);

  protected readonly items = computed(() => {
    const related = this.related();
    if (related?.id !== this.vacancyId()) return [];
    return similarItems(
      this.i18n.t(),
      this.i18n.formats(),
      related,
      this.vacancyId(),
      this.sites(),
    );
  });

  /** Opens the menu; `false` when the vacancy has no similar postings. */
  open(): boolean {
    const menu = this.menu();
    menu?.open();
    return menu !== undefined;
  }
}
