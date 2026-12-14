import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, DestroyRef, effect, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { exportUrl } from '../api/archive';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { PAGE_LOAD } from '../routing/stale-build';
import { ArchiveImport, Imported, RELOAD_MS } from './archive-import/archive-import';
import { LoadProblem } from '../shared/load-problem/load-problem';

export { RELOAD_MS };

/** `2026-11-27`: the day the server names an archive by, in the time zone of the pipeline. */
function today(zone: string | undefined): string {
  try {
    return new Intl.DateTimeFormat('en-CA', { timeZone: zone }).format(new Date());
  } catch {
    return new Intl.DateTimeFormat('en-CA').format(new Date());
  }
}

/**
 * Downloads of the configuration and of the whole database, and the import of such a file. A whole database
 * imported loads the app anew: everything it shows changed.
 */
@Component({
  selector: 'app-export-page',
  imports: [ArchiveImport, LoadProblem],
  templateUrl: './export-page.html',
  styleUrl: './export-page.css',
})
export class ExportPage {
  private readonly api = inject(JobsApi);
  private readonly pipeline = inject(PipelineStore);
  private readonly router = inject(Router);
  private readonly pageLoad = inject(PAGE_LOAD);
  private readonly destroyRef = inject(DestroyRef);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.archive);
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

  protected imported({ result }: Imported): void {
    if (result.scope === 'full') {
      this.reloadSoon();
      return;
    }
    this.takeLanguage.set(true);
    this.settings.reload();
    this.pipeline.reload();
  }

  private reloadSoon(): void {
    const timer = setTimeout(() => this.pageLoad(this.router.url), RELOAD_MS);
    this.destroyRef.onDestroy(() => clearTimeout(timer));
  }
}
