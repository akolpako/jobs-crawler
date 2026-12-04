import { Component, computed, inject, input, signal } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { TitleAudit as Audit } from '../../api/settings';
import { CellTemplate, Column, DataTable, TableRow } from '../../shared/data-table/data-table';

/** Near passes shown before "Show all". */
export const NEAR_PASSES_SHOWN = 20;

/**
 * What the saved title words do to the stored titles: per pass word what it lets through and how those vacancies
 * ended, per fail word what it drops, and the titles only fail words drop.
 */
@Component({
  selector: 'app-title-audit',
  imports: [DataTable, CellTemplate],
  template: `
    <section class="audit" aria-labelledby="audit-head">
      <h3 id="audit-head">{{ w().title }}</h3>
      <p class="sum">
        {{ w().sum(audit().titles, audit().passing) }}
      </p>

      <app-data-table
        [caption]="w().passWords"
        [columns]="passColumns()"
        [rows]="passRows()"
        [emptyText]="w().noPassWords"
      >
        <ng-template appCell="word" let-row
          ><code [class.zero]="row.passed === 0">{{ row.word }}</code></ng-template
        >
      </app-data-table>

      <app-data-table
        [caption]="w().failWords"
        [columns]="failColumns()"
        [rows]="failRows()"
        [emptyText]="w().noFailWords"
      >
        <ng-template appCell="word" let-row
          ><code [class.zero]="row.rejected === 0">{{ row.word }}</code></ng-template
        >
      </app-data-table>

      <h4>
        {{ w().nearPasses }} <small>{{ formats().number(audit().nearPasses.length) }}</small>
      </h4>
      <p class="sum">{{ w().nearLead }}</p>
      <app-data-table
        [caption]="w().nearPasses"
        [columns]="nearColumns()"
        [rows]="nearRows()"
        [emptyText]="w().noNear"
      />
      @if (hidden() > 0) {
        <button type="button" class="btn small more" (click)="showAll.set(true)">
          {{ w().showAll(audit().nearPasses.length) }}
        </button>
      }
    </section>
  `,
  styles: `
    .audit {
      margin-top: 32px;
    }
    h3 {
      font-size: var(--t-head);
      font-weight: 500;
    }
    h4 {
      margin-top: 20px;
      font-size: var(--t-body);
      font-weight: 500;
    }
    h4 small {
      margin-left: 6px;
      color: var(--muted);
      font-weight: 400;
    }
    .sum {
      margin-top: 4px;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .zero {
      color: var(--muted);
    }
    .more {
      margin-top: 8px;
    }
  `,
})
export class TitleAudit {
  readonly audit = input.required<Audit>();

  private readonly i18n = inject(I18n);
  protected readonly w = computed(() => this.i18n.t().settings.titleAudit);
  protected readonly formats = this.i18n.formats;

  protected readonly passColumns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    return [
      { key: 'word', header: c.passWord },
      { key: 'passed', header: c.passed, num: true },
      { key: 'unique', header: c.onlyByIt, num: true },
      { key: 'green', header: c.green, num: true },
      { key: 'yellow', header: c.yellow, num: true },
      { key: 'red', header: c.red, num: true },
      { key: 'filtered', header: c.filtered, num: true },
      { key: 'unrated', header: c.unrated, num: true, muted: true },
    ];
  });
  protected readonly failColumns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    return [
      { key: 'word', header: c.failWord },
      { key: 'rejected', header: c.rejected, num: true },
      { key: 'sole', header: c.onlyByIt, num: true },
    ];
  });
  protected readonly nearColumns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    return [
      { key: 'title', header: c.title },
      { key: 'passWords', header: c.passWords, muted: true },
      { key: 'failWords', header: c.failWords },
    ];
  });
  protected readonly showAll = signal(false);

  protected readonly passRows = computed<TableRow<unknown>[]>(() =>
    this.audit().pass.map((use) => ({
      key: use.word,
      data: { word: use.word, passed: use.passed, unique: use.unique, ...use.outcomes },
    })),
  );
  protected readonly failRows = computed<TableRow<unknown>[]>(() =>
    this.audit().fail.map((use) => ({ key: use.word, data: use })),
  );
  protected readonly hidden = computed(() =>
    this.showAll() ? 0 : Math.max(0, this.audit().nearPasses.length - NEAR_PASSES_SHOWN),
  );
  protected readonly nearRows = computed<TableRow<unknown>[]>(() => {
    const all = this.audit().nearPasses;
    const shown = this.showAll() ? all : all.slice(0, NEAR_PASSES_SHOWN);
    return shown.map((near) => ({
      key: near.id,
      data: {
        title: near.title,
        passWords: near.passWords.join(', '),
        failWords: near.failWords.join(', '),
      },
    }));
  });
}
