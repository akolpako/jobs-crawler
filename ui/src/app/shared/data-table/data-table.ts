import { NgTemplateOutlet } from '@angular/common';
import {
  Component,
  computed,
  contentChildren,
  Directive,
  inject,
  input,
  output,
  TemplateRef,
} from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

export interface Column {
  readonly key: string;
  readonly header: string;
  /** What the header means, in its bubble; none for a header that says it all. */
  readonly hint?: string;
  /** Right-aligned with tabular figures. */
  readonly num?: boolean;
  readonly muted?: boolean;
  readonly nowrap?: boolean;
  /** Left out under 600px, where a cell of another column carries the same words. */
  readonly wide?: boolean;
  /** Left out from 1180 to 1299px, where a pane beside the table leaves it too narrow; the pane carries the same. */
  readonly besidePane?: boolean;
}

/** A row of data, or a group line such as `Today` with the rows after it under it. */
export type TableRow<T> =
  | { readonly key: string; readonly data: T; readonly group?: undefined }
  | { readonly key: string; readonly group: string; readonly data?: undefined };

/**
 * The template of the cells of one column: `<ng-template appCell="role" let-row>…</ng-template>`. A column without
 * one shows the field of the row named by its key.
 */
@Directive({ selector: 'ng-template[appCell]' })
export class CellTemplate {
  readonly column = input.required<string>({ alias: 'appCell' });
  readonly template = inject<TemplateRef<{ $implicit: unknown }>>(TemplateRef);
}

/**
 * A table in a bordered card with a tinted header; optionally rows can be selected and one is current. The card scrolls
 * sideways where the table is wider than the screen, so it is a named region that takes the focus: the arrow keys
 * scroll it.
 */
@Component({
  selector: 'app-data-table',
  imports: [NgTemplateOutlet, Tip],
  host: { '[class.tight]': 'tight()' },
  template: `
    <div class="dt-wrap" tabindex="0" role="region" [attr.aria-label]="caption()">
      <table class="dt" [attr.aria-busy]="busy() || null">
        <caption class="sr-only">
          {{
            caption()
          }}
        </caption>
        <thead>
          <tr>
            @for (column of columns(); track column.key) {
              <th
                scope="col"
                [class.num]="column.num"
                [class.wide]="column.wide"
                [class.beside-pane]="column.besidePane"
              >
                @if (column.hint; as hint) {
                  <span class="th-tip" [appTip]="hint" tipReach>{{ column.header }}</span>
                } @else {
                  {{ column.header }}
                }
              </th>
            }
          </tr>
        </thead>
        <tbody>
          @for (row of rows(); track row.key) {
            @if (row.group !== undefined) {
              <tr class="group">
                <th scope="rowgroup" [attr.colspan]="columns().length">{{ row.group }}</th>
              </tr>
            } @else {
              <tr
                [class.selectable]="selectable()"
                [class.is-current]="row.key === current()"
                [attr.tabindex]="selectable() ? 0 : null"
                [attr.aria-selected]="selectable() ? row.key === current() : null"
                (click)="pick(row.key)"
                (keydown.enter)="pick(row.key)"
              >
                @for (column of columns(); track column.key) {
                  <td
                    [class.num]="column.num"
                    [class.muted]="column.muted"
                    [class.nowrap]="column.nowrap"
                    [class.wide]="column.wide"
                    [class.beside-pane]="column.besidePane"
                  >
                    @if (templates().get(column.key); as cell) {
                      <ng-container *ngTemplateOutlet="cell; context: { $implicit: row.data }" />
                    } @else {
                      {{ field(row.data, column.key) }}
                    }
                  </td>
                }
              </tr>
            }
          } @empty {
            <tr>
              <td class="empty" [attr.colspan]="columns().length">
                <div class="empty-text">{{ empty() }}</div>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
  styles: `
    .dt-wrap {
      margin-top: 12px;
      border-block: 1px solid var(--line);
      overflow-x: auto;
      container-type: inline-size;
    }
    .dt-wrap:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .dt {
      width: 100%;
      border-collapse: collapse;
      font-size: var(--t-body);
    }
    th {
      padding: 8px 12px;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
      text-align: left;
      white-space: nowrap;
      border-bottom: 1px solid var(--line);
    }
    .th-tip {
      text-decoration: underline dotted var(--line-strong);
      text-underline-offset: 3px;
    }
    td {
      padding: 8px 12px;
      border-top: 1px solid var(--line);
      vertical-align: middle;
    }
    tbody tr:first-child td {
      border-top: 0;
    }
    .num {
      text-align: right;
      font-variant-numeric: tabular-nums;
    }
    .nowrap {
      white-space: nowrap;
    }
    .muted {
      color: var(--muted);
    }
    .selectable {
      cursor: pointer;
    }
    .selectable:hover {
      background: var(--panel-2);
    }
    .is-current {
      background: var(--accent-soft);
    }
    .group th {
      padding: 6px 12px;
      border-bottom: 0;
      border-top: 1px solid var(--line);
      background: var(--panel-2);
      color: var(--faint);
    }
    tbody tr:first-child.group th {
      border-top: 0;
    }
    @media (min-width: 1180px) and (max-width: 1299px) {
      .beside-pane {
        display: none;
      }
    }
    @media (max-width: 599px) {
      .wide {
        display: none;
      }
    }
    /* Narrow cells for a table in one column of a page; the first column starts at the edge of the column. */
    :host(.tight) th,
    :host(.tight) td:not(.empty) {
      padding: 8px 6px;
    }
    :host(.tight) th:first-child,
    :host(.tight) td:first-child:not(.empty) {
      padding-left: 0;
    }
    /* Headers of many number columns, which may take two lines before the table scrolls sideways. */
    :host(.wrap-heads) th {
      white-space: normal;
      vertical-align: bottom;
    }
    .empty {
      padding: 0;
      color: var(--muted);
      text-align: center;
    }
    /* A table wider than its scroll area centres the text in the part that is seen. */
    .empty-text {
      position: sticky;
      left: 0;
      box-sizing: border-box;
      width: 100cqi;
      padding: 24px 12px;
    }
  `,
})
export class DataTable {
  private readonly i18n = inject(I18n);
  private readonly t = this.i18n.t;
  readonly columns = input.required<readonly Column[]>();
  readonly rows = input.required<readonly TableRow<unknown>[]>();
  /** For screen readers: what the table holds. */
  readonly caption = input.required<string>();
  readonly selectable = input(false);
  /** Key of the current row; `null` for none. */
  readonly current = input<string | null>(null);
  readonly busy = input(false);
  /** Narrow cells, for a table that has to fit one column of a page, even on a phone. */
  readonly tight = input(false);
  readonly emptyText = input<string>();
  protected readonly empty = computed(() => this.emptyText() ?? this.t().shared.table.empty);
  /** Key of the row chosen by a click or Enter. */
  readonly picked = output<string>();

  private readonly cells = contentChildren(CellTemplate);
  protected readonly templates = computed(
    () => new Map(this.cells().map((cell) => [cell.column(), cell.template])),
  );

  protected field(data: unknown, key: string): unknown {
    const value =
      typeof data === 'object' && data !== null ? (data as Record<string, unknown>)[key] : '';
    return typeof value === 'number' ? this.i18n.formats().number(value) : value;
  }

  protected pick(key: string): void {
    if (this.selectable()) this.picked.emit(key);
  }
}
