import { Component, computed, inject, input, output } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { ImportPreview as Preview } from '../../api/archive';
import { CellTemplate, Column, DataTable, TableRow } from '../../shared/data-table/data-table';
import { WriteControl } from '../../shared/writes';
import {
  ArchiveWords,
  collectionName,
  configChange,
  exportedWords,
  scopeName,
  switchedOnWords,
} from '../archive-words';

interface Line {
  readonly name: string;
  readonly change: string;
  readonly archive: string;
  readonly stored: string;
}

/**
 * What an archive holds against what is stored, before the import: the kind of archive and when it was exported,
 * what the import does, the sites it switches on, a line a collection, and the way on. A configuration says what
 * happens to each part.
 */
@Component({
  selector: 'app-import-preview',
  imports: [DataTable, CellTemplate, WriteControl],
  template: `
    <div class="body">
      <p class="note kind">{{ kindLine() }}</p>
      @if (preview().scope === 'full') {
        <p class="what">
          <b>{{ w().replaces }}</b> {{ w().replacesText }}
        </p>
      } @else {
        <p class="what">
          <b>{{ w().imports }}</b> {{ w().importsText }}
        </p>
      }
      @if (switchedOn(); as sites) {
        <p class="notice-warn switched-on">{{ sites }}</p>
      }
      <app-data-table [caption]="w().holds" [columns]="columns()" [rows]="rows()">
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
      <span class="say" role="status">{{ busy() ? w().importingKeepOpen : w().asksOnceMore }}</span>
      <span class="acts">
        <button type="button" class="btn" [appWrite]="busy()" (click)="cancelled.emit()">
          {{ w().cancel }}
        </button>
        <button type="button" class="btn primary" [appWrite]="busy()" (click)="confirmed.emit()">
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
    .switched-on {
      line-height: 1.5;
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
  private readonly i18n = inject(I18n);
  protected readonly w = computed(() => this.i18n.t().settings.archive.preview);
  private readonly words = computed<ArchiveWords>(() => ({
    w: this.i18n.t().settings.archive,
    formats: this.i18n.formats(),
  }));
  readonly preview = input.required<Preview>();
  /** The names of the sites by id, for those the import switches on. */
  readonly sourceNames = input<Readonly<Record<string, string>>>({});
  /** While the import runs: nothing on the card can be pressed. */
  readonly busy = input(false);
  /** Why the last import did not go through; `null` for none. */
  readonly error = input<string | null>(null);
  readonly cancelled = output();
  /** The user goes on to the question before the import. */
  readonly confirmed = output();

  protected readonly kindLine = computed(() =>
    [
      scopeName(this.words(), this.preview()),
      exportedWords(this.words(), this.preview()),
      this.w().schema(this.preview().schemaVersion),
    ]
      .filter(Boolean)
      .join(' · '),
  );
  protected readonly switchedOn = computed(() =>
    switchedOnWords(this.words(), this.preview(), this.sourceNames()),
  );
  protected readonly columns = computed<readonly Column[]>(() => {
    const c = this.w().columns;
    const full: Column[] = [
      { key: 'name', header: c.name },
      { key: 'archive', header: c.archive, num: true },
      { key: 'stored', header: c.stored, num: true },
    ];
    return this.preview().scope === 'full'
      ? full
      : [...full, { key: 'change', header: c.change, muted: true, wide: true }];
  });
  protected readonly rows = computed<TableRow<Line>[]>(() => {
    const preview = this.preview();
    return preview.collections.map((counted) => ({
      key: counted.collection,
      data: {
        name: collectionName(this.words(), counted.collection),
        change: preview.scope === 'config' ? configChange(this.words(), preview, counted) : '',
        archive: this.i18n.formats().number(counted.archive),
        stored: this.i18n.formats().number(counted.stored),
      },
    }));
  });
  protected readonly goLabel = computed(() => {
    const full = this.preview().scope === 'full';
    const w = this.w();
    if (this.busy()) return full ? w.replacing : w.importing;
    return full ? w.replaceGo : w.importGo;
  });
}
