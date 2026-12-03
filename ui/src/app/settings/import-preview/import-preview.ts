import { Component, computed, input, output } from '@angular/core';
import { ImportPreview as Preview } from '../../api/archive';
import { CellTemplate, Column, DataTable, TableRow } from '../../shared/data-table/data-table';
import { collectionName, configChange, count, exportedWords, scopeName } from '../archive-words';

interface Line {
  readonly name: string;
  readonly change: string;
  readonly archive: string;
  readonly stored: string;
}

const FULL_COLUMNS: readonly Column[] = [
  { key: 'name', header: 'Collection' },
  { key: 'archive', header: 'In the file', num: true },
  { key: 'stored', header: 'Stored now', num: true },
];
const CONFIG_COLUMNS: readonly Column[] = [
  ...FULL_COLUMNS,
  { key: 'change', header: 'What happens', muted: true, wide: true },
];

/**
 * What an archive holds against what is stored, before the import: the kind of archive and when it was exported,
 * what the import does, a line a collection, and the way on. A configuration says what happens to each part.
 */
@Component({
  selector: 'app-import-preview',
  imports: [DataTable, CellTemplate],
  template: `
    <div class="body">
      <p class="note kind">{{ kindLine() }}</p>
      @if (preview().scope === 'full') {
        <p class="what">
          <b>Replaces the whole database.</b> Everything stored now is deleted and the file’s
          documents take its place. Export the whole database first to keep a copy.
        </p>
      } @else {
        <p class="what">
          <b>Imports the configuration.</b> Vacancies, runs and places stay as they are.
        </p>
      }
      <app-data-table caption="What the file holds" [columns]="columns()" [rows]="rows()">
        <ng-template appCell="name" let-line
          >{{ line.name }}
          @if (line.change; as change) {
            <span class="inline-change">{{ change }}</span>
          }
        </ng-template>
      </app-data-table>
      @if (error(); as message) {
        <p class="notice-error" role="alert">{{ message }}</p>
      }
    </div>
    <div class="foot">
      <span class="say" role="status">{{
        busy()
          ? 'Importing. Keep this page open until it is done.'
          : 'Asks once more before anything is replaced.'
      }}</span>
      <span class="acts">
        <button type="button" class="btn" [disabled]="busy()" (click)="cancelled.emit()">
          Cancel
        </button>
        <button type="button" class="btn primary" [disabled]="busy()" (click)="confirmed.emit()">
          {{ goLabel() }}
        </button>
      </span>
    </div>
  `,
  styles: `
    .body {
      display: grid;
      gap: 12px;
      padding: 12px 14px 14px;
    }
    .body > * {
      margin: 0;
    }
    .what {
      font-size: var(--t-body);
      line-height: 1.5;
    }
    .what b {
      font-weight: 500;
    }
    .inline-change {
      display: none;
      margin-top: 2px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .foot {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: flex-end;
      gap: 8px 12px;
      padding: 10px 14px;
      border-top: 1px solid var(--line);
      background: var(--panel-2);
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .say {
      flex: 1;
      min-width: 220px;
      line-height: 1.5;
    }
    .acts {
      display: flex;
      gap: 8px;
    }
    @media (max-width: 599px) {
      .inline-change {
        display: block;
      }
    }
  `,
})
export class ImportPreview {
  readonly preview = input.required<Preview>();
  /** While the import runs: nothing on the card can be pressed. */
  readonly busy = input(false);
  /** Why the last import did not go through; `null` for none. */
  readonly error = input<string | null>(null);
  readonly cancelled = output();
  /** The user goes on to the question before the import. */
  readonly confirmed = output();

  protected readonly kindLine = computed(() =>
    [
      scopeName(this.preview()),
      exportedWords(this.preview()),
      `schema ${this.preview().schemaVersion}`,
    ]
      .filter(Boolean)
      .join(' · '),
  );
  protected readonly columns = computed(() =>
    this.preview().scope === 'full' ? FULL_COLUMNS : CONFIG_COLUMNS,
  );
  protected readonly rows = computed<TableRow<Line>[]>(() => {
    const preview = this.preview();
    return preview.collections.map((counted) => ({
      key: counted.collection,
      data: {
        name: collectionName(counted.collection),
        change: preview.scope === 'config' ? configChange(preview, counted) : '',
        archive: count(counted.archive),
        stored: count(counted.stored),
      },
    }));
  });
  protected readonly goLabel = computed(() => {
    const full = this.preview().scope === 'full';
    if (this.busy()) return full ? 'Replacing…' : 'Importing…';
    return full ? 'Replace the database…' : 'Import the configuration…';
  });
}
