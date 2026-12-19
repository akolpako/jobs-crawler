import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, output, signal } from '@angular/core';
import { ImportPreview as Preview, ImportResult } from '../../api/archive';
import { JobsApi } from '../../api/jobs-api';
import { problemMessage } from '../../api/problem';
import type { Catalog } from '../../i18n/en';
import { I18n } from '../../i18n/i18n';
import { Confirmation } from '../../shared/confirm/confirmation';
import { Writes } from '../../shared/writes';
import { ArchiveWords, importedWords, importQuestion } from '../archive-words';
import { ImportPreview } from '../import-preview/import-preview';

/** How long the line of a whole database imported stays before the app loads anew. */
export const RELOAD_MS = 1500;

/** The target of the import in `Writes`. */
const IMPORT_TARGET = 'archive-import';

/** Where the import stands; `bad` is a file the preview refused or could not check. */
type Step = 'none' | 'checking' | 'preview' | 'importing' | 'done' | 'bad';

interface Failure {
  readonly text: string;
  /** The server did not answer: the same file may go again. */
  readonly retry: boolean;
}

/** What an import wrote, with the preview it was asked from. */
export interface Imported {
  readonly result: ImportResult;
  readonly preview: Preview;
}

/** The sentence with its full stop: the server's details end without one. */
function sentence(text: string): string {
  return /[.!?…]$/.test(text) ? text : `${text}.`;
}

function failure(t: Catalog, error: unknown): Failure {
  const w = t.settings.archive.failure;
  const problem = sentence(problemMessage(error, t.problem));
  if (!(error instanceof HttpErrorResponse)) {
    return { text: w.unchanged(problem), retry: false };
  }
  if (error.status === 400) {
    return { text: w.cannotImport(problem), retry: false };
  }
  if (error.status === 409) {
    return { text: w.busy(problem), retry: false };
  }
  if (error.status === 0) {
    return { text: w.noAnswer, retry: true };
  }
  return { text: w.unchanged(problem), retry: error.status >= 500 };
}

/**
 * The import of an archive: the file, its preview, the question and `POST /api/import`. The server keeps nothing
 * between the preview and the import, so the file chosen here goes twice: once to be checked and counted, once,
 * after the question, to be imported. What follows an import is the page's: it hears `imported`.
 * With the class `flat` the widget draws no paddings and hairlines of its own, for a panel that has them.
 */
@Component({
  selector: 'app-archive-import',
  imports: [ImportPreview],
  template: `
    <div class="body">
      @switch (step()) {
        @case ('checking') {
          <p class="note" role="status">{{ w().checking(file()?.name ?? '') }}</p>
        }
        @case ('importing') {}
        @default {
          <div class="pick">
            <input
              type="file"
              id="archive-file"
              accept=".zip,application/zip"
              (change)="chosen($event)"
            />
            <label for="archive-file" class="btn">{{
              file() ? w().chooseAnother : (chooseLabel() ?? w().choose)
            }}</label>
            <span class="chosen">{{ file()?.name ?? chooseHint() ?? w().chooseHint }}</span>
          </div>
        }
      }
      @if (checkFailure(); as failed) {
        <p class="notice-error" role="alert">
          {{ failed.text }}
          @if (failed.retry) {
            <button type="button" class="link" (click)="retry()">{{ w().tryAgain }}</button>
          }
        </p>
      }
      @if (done(); as words) {
        <p class="notice-ok" role="status">{{ words }}</p>
      }
    </div>
    @if (preview(); as checked) {
      @if (step() === 'preview' || step() === 'importing') {
        <app-import-preview
          [preview]="checked"
          [sourceNames]="sourceNames()"
          [busy]="step() === 'importing'"
          [error]="importError()"
          (cancelled)="cancel()"
          (confirmed)="confirm()"
        />
      }
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .body {
      display: grid;
      gap: 12px;
      padding: 12px 14px;
    }
    .body > p {
      margin: 0;
    }
    .pick {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px 12px;
    }
    .pick input {
      position: absolute;
      width: 1px;
      height: 1px;
      opacity: 0;
    }
    .pick input:focus-visible + .btn {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .chosen {
      color: var(--muted);
      font-size: var(--t-body);
      overflow-wrap: anywhere;
    }
    .link {
      padding: 0;
      border: 0;
      background: none;
      color: inherit;
      font: inherit;
      font-weight: 500;
      text-decoration: underline;
      cursor: pointer;
    }
    app-import-preview {
      display: block;
      border-top: 1px solid var(--line);
    }
    :host(.flat) .body {
      padding: 0;
    }
    :host(.flat) app-import-preview {
      margin-top: 12px;
    }
  `,
})
export class ArchiveImport {
  private readonly api = inject(JobsApi);
  private readonly confirmation = inject(Confirmation);
  private readonly writes = inject(Writes);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.archive);
  private readonly words = computed<ArchiveWords>(() => ({
    w: this.w(),
    formats: this.i18n.formats(),
  }));

  /** The label of the button before a file is chosen; that of Settings when not given. */
  readonly chooseLabel = input<string | null>(null);
  /** The line beside the button before a file is chosen; that of Settings when not given. */
  readonly chooseHint = input<string | null>(null);
  readonly imported = output<Imported>();

  protected readonly file = signal<File | null>(null);
  protected readonly step = signal<Step>('none');
  protected readonly preview = signal<Preview | null>(null);
  /** The names of the sites by id, read when the import of the preview switches some on. */
  protected readonly sourceNames = signal<Readonly<Record<string, string>>>({});
  /** Why the file was not checked, under the file chooser. */
  protected readonly checkFailure = signal<Failure | null>(null);
  /** Why the import did not go through, on the card of the preview. */
  protected readonly importError = signal<string | null>(null);
  protected readonly done = signal<string | null>(null);

  protected chosen(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.item(0) ?? null;
    input.value = '';
    if (!file) return;
    this.file.set(file);
    void this.check(file);
  }

  protected retry(): void {
    const file = this.file();
    if (file) void this.check(file);
  }

  protected cancel(): void {
    this.file.set(null);
    this.preview.set(null);
    this.importError.set(null);
    this.step.set('none');
  }

  protected confirm(): Promise<void> {
    return this.writes.run(IMPORT_TARGET, () => this.importFile());
  }

  private async importFile(): Promise<void> {
    const file = this.file();
    const preview = this.preview();
    if (!file || !preview) return;
    const question = importQuestion(this.words(), preview, file.name, this.sourceNames());
    if (!(await this.confirmation.ask(question))) return;
    this.importError.set(null);
    this.step.set('importing');
    try {
      const result = await this.api.importArchive(file);
      this.done.set(importedWords(this.words(), result, preview));
      this.step.set('done');
      this.imported.emit({ result, preview });
    } catch (error) {
      this.importError.set(failure(this.t(), error).text);
      this.step.set('preview');
    }
  }

  private async check(file: File): Promise<void> {
    this.preview.set(null);
    this.checkFailure.set(null);
    this.importError.set(null);
    this.done.set(null);
    this.step.set('checking');
    try {
      const preview = await this.api.previewImport(file);
      this.sourceNames.set(await this.namesOfSwitchedOn(preview));
      this.preview.set(preview);
      this.step.set('preview');
    } catch (error) {
      this.checkFailure.set(failure(this.t(), error));
      this.step.set('bad');
    }
  }

  /** Without an answer the sites keep their ids, as on the other screens: the import is not held up by it. */
  private async namesOfSwitchedOn(preview: Preview): Promise<Readonly<Record<string, string>>> {
    if (preview.switchedOnSources.length === 0) return {};
    try {
      const sources = await this.api.readSources();
      return Object.fromEntries(sources.map((s) => [s.id, s.badge?.name ?? s.id]));
    } catch {
      return {};
    }
  }
}
