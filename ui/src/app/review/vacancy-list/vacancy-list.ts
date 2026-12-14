import { NgTemplateOutlet } from '@angular/common';
import { Component, input, output, TemplateRef, inject } from '@angular/core';
import { ReviewRow } from '../../api/review';
import { Outcome, VacancyRow } from '../vacancy-row/vacancy-row';
import { I18n } from '../../i18n/i18n';

/**
 * The rows of a Review list in a bordered table. It owns nothing: the page says which row is current, which are
 * decided and what the current row shows when expanded.
 */
@Component({
  selector: 'app-vacancy-list',
  imports: [VacancyRow, NgTemplateOutlet],
  template: `
    <ol class="rows" [attr.aria-label]="label() ?? t().review.vacancies">
      @for (row of rows(); track row.id) {
        <li
          app-vacancy-row
          [attr.data-id]="row.id"
          [row]="row"
          [current]="row.id === current()"
          [logo]="logo()(row.companyId)"
          [expanded]="row.id === current() && expansion() !== null"
          [outcome]="outcomes()[row.id] ?? null"
          [busy]="busy()(row.id)"
          (picked)="picked.emit(row.id)"
          (undone)="undone.emit(row.id)"
        >
          @if (row.id === current() && expansion(); as template) {
            <ng-container *ngTemplateOutlet="template; context: { $implicit: row }" />
          }
        </li>
      }
    </ol>
  `,
  styles: `
    .rows {
      margin: 0;
      padding: 0;
      list-style: none;
      margin-inline: -16px;
      border-top: 1px solid var(--line-strong);
      border-bottom: 1px solid var(--line);
      overflow: hidden;
    }
  `,
})
export class VacancyList {
  protected readonly t = inject(I18n).t;
  readonly rows = input.required<readonly ReviewRow[]>();
  readonly current = input<string | null>(null);
  /** Decided rows of this visit by id. */
  readonly outcomes = input<Readonly<Record<string, Outcome>>>({});
  /** What the current row shows under its head; `null` when the reading pane shows it instead. */
  readonly expansion = input<TemplateRef<{ $implicit: ReviewRow }> | null>(null);
  readonly label = input<string>();
  /** The logo of a company by its id, for the rows without a score; `null` for the initials. */
  readonly logo = input<(companyId: string | null) => string | null>(() => null);
  /** Whether a request on the vacancy of an id is in flight. */
  readonly busy = input<(id: string) => boolean>(() => false);
  /** The id of the clicked row. */
  readonly picked = output<string>();
  /** The id of a decided row whose Undo was pressed. */
  readonly undone = output<string>();
}
