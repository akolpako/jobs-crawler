import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, effect, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { exportUrl, ImportPreview as Preview } from '../api/archive';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { PAGE_LOAD } from '../routing/stale-build';
import { Confirmation } from '../shared/confirm/confirmation';
import type { Catalog } from '../i18n/en';
import { ArchiveWords, importedWords, importQuestion } from './archive-words';
import { ImportPreview } from './import-preview/import-preview';

/** How long the line of a whole database imported stays before the app loads anew. */
export const RELOAD_MS = 1500;

/** Where the import stands; `bad` is a file the preview refused or could not check. */
type Step = 'none' | 'checking' | 'preview' | 'importing' | 'done' | 'bad';

interface Failure {
  readonly text: string;
  /** The server did not answer: the same file may go again. */
  readonly retry: boolean;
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

/** `2026-11-27`: the day the server names an archive by, in the time zone of the pipeline. */
function today(zone: string | undefined): string {
  try {
    return new Intl.DateTimeFormat('en-CA', { timeZone: zone }).format(new Date());
  } catch {
    return new Intl.DateTimeFormat('en-CA').format(new Date());
  }
}

/**
 * Downloads of the configuration and of the whole database, and the import of such a file. The server keeps nothing
 * between the preview and the import, so the file chosen here goes twice: once to be checked and counted, once,
 * after the question, to be imported. A whole database imported loads the app anew: everything it shows changed.
 */
@Component({
  selector: 'app-export-page',
  imports: [ImportPreview],
  templateUrl: './export-page.html',
  styleUrl: './export-page.css',
})
export class ExportPage {
  private readonly api = inject(JobsApi);
  private readonly confirmation = inject(Confirmation);
  private readonly pipeline = inject(PipelineStore);
  private readonly router = inject(Router);
  private readonly pageLoad = inject(PAGE_LOAD);
  private readonly destroyRef = inject(DestroyRef);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.archive);
  private readonly words = computed<ArchiveWords>(() => ({
    w: this.w(),
    formats: this.i18n.formats(),
  }));
  /** A configuration was imported: the language of its settings is taken once they are read again. */
  private readonly takeLanguage = signal(false);

  protected readonly settings = this.api.settings();

  constructor() {
    effect(() => {
      if (!this.takeLanguage() || this.settings.status() !== 'resolved') return;
      this.takeLanguage.set(false);
      void this.i18n.use(this.settings.value()?.language ?? 'en');
    });
  }
  /** No settings yet (404): the configuration cannot be exported, the rest of the page works. */
  protected readonly unconfigured = computed(() => {
    const error = this.settings.error();
    return error instanceof HttpErrorResponse && error.status === 404;
  });
  protected readonly loadError = computed(() => {
    const error = this.settings.error();
    return error && !this.unconfigured() ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly ready = computed(() => this.settings.hasValue() || this.unconfigured());

  protected readonly configUrl = exportUrl('config');
  protected readonly fullUrl = exportUrl('full');
  protected readonly day = computed(() =>
    today(this.settings.hasValue() ? this.settings.value().schedule.zone : undefined),
  );

  protected readonly file = signal<File | null>(null);
  protected readonly step = signal<Step>('none');
  protected readonly preview = signal<Preview | null>(null);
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

  protected async confirm(): Promise<void> {
    const file = this.file();
    const preview = this.preview();
    if (!file || !preview) return;
    if (!(await this.confirmation.ask(importQuestion(this.words(), preview, file.name)))) return;
    this.importError.set(null);
    this.step.set('importing');
    try {
      const result = await this.api.importArchive(file);
      this.done.set(importedWords(this.words(), result, preview));
      this.step.set('done');
      if (result.scope === 'full') {
        this.reloadSoon();
      } else {
        this.takeLanguage.set(true);
        this.settings.reload();
        this.pipeline.reload();
      }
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
      this.preview.set(await this.api.previewImport(file));
      this.step.set('preview');
    } catch (error) {
      this.checkFailure.set(failure(this.t(), error));
      this.step.set('bad');
    }
  }

  private reloadSoon(): void {
    const timer = setTimeout(() => this.pageLoad(this.router.url), RELOAD_MS);
    this.destroyRef.onDestroy(() => clearTimeout(timer));
  }
}
