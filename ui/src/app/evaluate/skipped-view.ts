import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { PipelineStore } from '../pipeline/pipeline-store';
import { EmptyState } from '../shared/empty-state/empty-state';
import { Pill } from '../shared/pill/pill';
import { Sheet } from '../shared/sheet/sheet';

/**
 * The vacancies the built-in evaluation passes over after one of its runs gave up on them, why and when, and Evaluate
 * again, which lets the next built-in run take them all. Evaluate again waits while a built-in run goes.
 */
@Component({
  selector: 'app-skipped-view',
  imports: [Sheet, EmptyState, Pill, RouterLink],
  template: `
    <app-sheet>
      <div class="screen-head">
        <div>
          <h2>{{ t().evaluate.nav.skipped }}</h2>
          <p>{{ w().lead }}</p>
        </div>
      </div>
      @if (items().length > 0) {
        <div class="actions">
          <button
            class="btn primary"
            type="button"
            [disabled]="busy() || resetting()"
            (click)="reset()"
          >
            {{ resetting() ? w().resetting : w().reset }}
          </button>
          @if (busy()) {
            <span class="note">{{ w().resetBusy }}</span>
          }
        </div>
      }
      @if (failure(); as message) {
        <p class="notice-error message" role="alert">{{ message }}</p>
      }
      @if (done()) {
        <p class="note message" role="status">{{ w().resetDone }}</p>
      }
      @if (loadError(); as message) {
        <p class="notice-error message" role="alert">{{ message }}</p>
      }
      @if (skipped.hasValue()) {
        @if (items().length > 0) {
          <ul class="skipped" [attr.aria-label]="w().list">
            @for (item of items(); track item.vacancyId) {
              <li>
                <div class="head">
                  <a class="title" [routerLink]="['/vacancy', item.vacancyId]">{{ item.title }}</a>
                  <app-pill
                    [text]="t().evaluate.steps[item.stage === 'rating' ? 'rating' : 'filter']"
                    [tone]="item.stage === 'rating' ? 'violet' : 'neutral'"
                  />
                </div>
                <span class="company">{{ item.company ?? t().shared.hiddenEmployer }}</span>
                <span class="reason">{{ item.reason }}</span>
                <span class="meta"
                  >{{ refused(item.refusedAt) }} ·
                  <a
                    [routerLink]="['/evaluate']"
                    [queryParams]="{ view: 'runs', id: item.runId }"
                    >{{ w().run }}</a
                  ></span
                >
              </li>
            }
          </ul>
        } @else {
          <div class="list-empty">
            <app-empty-state [title]="w().emptyTitle" [text]="w().emptyText" />
          </div>
        }
      } @else if (skipped.isLoading()) {
        <p class="note" role="status">{{ t().common.loading }}</p>
      }
    </app-sheet>
  `,
  styleUrl: './evaluate.css',
  styles: `
    .actions {
      align-items: center;
    }
    .skipped {
      max-width: 720px;
      margin: 16px 0 0;
      padding: 0;
      list-style: none;
    }
    .skipped li {
      display: grid;
      gap: 2px;
      padding: 12px 0;
      border-top: 1px solid var(--line);
    }
    .skipped li:first-child {
      border-top: 0;
    }
    .head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }
    .title {
      font-weight: 500;
    }
    .company {
      color: var(--muted);
    }
    .reason {
      overflow-wrap: anywhere;
    }
    .meta {
      color: var(--muted);
      font-size: var(--t-meta);
    }
  `,
})
export class SkippedView {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly pipeline = inject(PipelineStore);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().evaluate.skipped);

  protected readonly skipped = this.api.skippedVacancies();
  protected readonly items = computed(() => (this.skipped.hasValue() ? this.skipped.value() : []));
  /** A built-in run goes, so the server would refuse the reset. */
  protected readonly busy = computed(() => {
    const state = this.pipeline.value()?.evaluate.builtIn.state;
    return state !== undefined && state !== 'idle';
  });
  protected readonly resetting = signal(false);
  protected readonly done = signal(false);
  /** Why the last reset failed, kept as the error so its text follows the language. */
  private readonly resetError = signal<unknown>(null);

  protected readonly failure = computed(() => {
    const error = this.resetError();
    if (error === null) return null;
    return error instanceof HttpErrorResponse && error.status === 409
      ? this.w().resetConflict
      : problemMessage(error, this.t().problem);
  });
  protected readonly loadError = computed(() => {
    const error = this.skipped.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });

  constructor() {
    let seen: number | undefined;
    effect(() => {
      const count = this.pipeline.value()?.evaluate.builtIn.skipped;
      untracked(() => {
        const before = seen;
        seen = count;
        if (before !== undefined && count !== before && this.skipped.hasValue()) {
          this.skipped.reload();
        }
      });
    });
  }

  protected refused(at: string): string {
    return this.w().refused(this.i18n.formats().dateTime(at));
  }

  protected async reset(): Promise<void> {
    this.resetting.set(true);
    this.resetError.set(null);
    this.done.set(false);
    try {
      await this.api.resetSkipped();
      this.done.set(true);
    } catch (error) {
      this.resetError.set(error);
    } finally {
      this.resetting.set(false);
      this.skipped.reload();
      this.pipeline.reload();
    }
  }
}
