import { Component, computed, input, signal } from '@angular/core';
import { TitleAudit as Audit } from '../../api/settings';
import { CellTemplate, Column, DataTable, TableRow } from '../../shared/data-table/data-table';

/** Near passes shown before "Show all". */
export const NEAR_PASSES_SHOWN = 20;

const PASS_COLUMNS: readonly Column[] = [
  { key: 'word', header: 'Pass word' },
  { key: 'passed', header: 'Lets through', num: true },
  { key: 'unique', header: 'Only by it', num: true },
  { key: 'green', header: 'Green', num: true },
  { key: 'yellow', header: 'Yellow', num: true },
  { key: 'red', header: 'Red', num: true },
  { key: 'filtered', header: 'Hard rule', num: true },
  { key: 'unrated', header: 'Not rated', num: true, muted: true },
];

const FAIL_COLUMNS: readonly Column[] = [
  { key: 'word', header: 'Fail word' },
  { key: 'rejected', header: 'Drops', num: true },
  { key: 'sole', header: 'Only by it', num: true },
];

const NEAR_COLUMNS: readonly Column[] = [
  { key: 'title', header: 'Title' },
  { key: 'passWords', header: 'Pass words', muted: true },
  { key: 'failWords', header: 'Cut by' },
];

/**
 * What the saved title words do to the stored titles: per pass word what it lets through and how those vacancies
 * ended, per fail word what it drops, and the titles only fail words drop.
 */
@Component({
  selector: 'app-title-audit',
  imports: [DataTable, CellTemplate],
  template: `
    <section class="audit" aria-labelledby="audit-head">
      <h3 id="audit-head">What the words do</h3>
      <p class="sum">
        The saved words judge {{ audit().titles }} stored titles now: {{ audit().passing }} pass. A
        title counts for a fail word only when it has a pass word.
      </p>

      <app-data-table
        caption="Pass words"
        [columns]="passColumns"
        [rows]="passRows()"
        emptyText="No pass words."
      >
        <ng-template appCell="word" let-row
          ><code [class.zero]="row.passed === 0">{{ row.word }}</code></ng-template
        >
      </app-data-table>

      <app-data-table
        caption="Fail words"
        [columns]="failColumns"
        [rows]="failRows()"
        emptyText="No fail words."
      >
        <ng-template appCell="word" let-row
          ><code [class.zero]="row.rejected === 0">{{ row.word }}</code></ng-template
        >
      </app-data-table>

      <h4>
        Near passes <small>{{ audit().nearPasses.length }}</small>
      </h4>
      <p class="sum">Titles with a pass word that only fail words drop.</p>
      <app-data-table
        caption="Near passes"
        [columns]="nearColumns"
        [rows]="nearRows()"
        emptyText="No title with a pass word is dropped."
      />
      @if (hidden() > 0) {
        <button type="button" class="btn small more" (click)="showAll.set(true)">
          Show all {{ audit().nearPasses.length }}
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

  protected readonly passColumns = PASS_COLUMNS;
  protected readonly failColumns = FAIL_COLUMNS;
  protected readonly nearColumns = NEAR_COLUMNS;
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
