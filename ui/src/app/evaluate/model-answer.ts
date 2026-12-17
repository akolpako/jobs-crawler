import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { I18n } from '../i18n/i18n';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { More } from '../shared/more/more';

type AnswerState =
  | { readonly kind: 'closed' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'gone' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'shown'; readonly text: string };

/** The answer of one model call behind a disclosure line, read when the user opens it. */
@Component({
  selector: 'app-model-answer',
  imports: [More, LoadProblem],
  template: `
    <app-more [label]="words().answer" (toggled)="opened($event)">
      @switch (state().kind) {
        @case ('loading') {
          <p class="note">{{ t().common.loading }}</p>
        }
        @case ('gone') {
          <p class="note">{{ words().answerGone }}</p>
        }
        @case ('failed') {
          <app-load-problem [text]="message()" (retried)="load()" />
        }
        @case ('shown') {
          <pre tabindex="0">{{ text() }}</pre>
        }
      }
    </app-more>
  `,
  styles: `
    :host {
      display: block;
    }
    app-more {
      margin-top: 2px;
    }
    .note {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    pre {
      max-height: 320px;
      margin: 0;
      padding: 8px 10px;
      overflow: auto;
      border: 1px solid var(--line);
      border-radius: 6px;
      font-size: var(--t-meta);
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
  `,
})
export class ModelAnswer {
  private readonly api = inject(JobsApi);
  protected readonly t = inject(I18n).t;
  protected readonly words = computed(() => this.t().evaluate.runs.history);

  readonly runId = input.required<string>();
  readonly callId = input.required<string>();

  protected readonly state = signal<AnswerState>({ kind: 'closed' });
  protected readonly message = computed(() => {
    const state = this.state();
    return state.kind === 'failed' ? state.message : '';
  });
  protected readonly text = computed(() => {
    const state = this.state();
    return state.kind === 'shown' ? state.text : '';
  });

  protected opened(open: boolean): void {
    if (open && this.state().kind === 'closed') void this.load();
  }

  protected async load(): Promise<void> {
    this.state.set({ kind: 'loading' });
    try {
      const { answer } = await this.api.modelAnswer(this.runId(), this.callId());
      this.state.set({ kind: 'shown', text: pretty(answer) });
    } catch (error) {
      this.state.set(
        error instanceof HttpErrorResponse && error.status === 404
          ? { kind: 'gone' }
          : { kind: 'failed', message: problemMessage(error, this.t().problem) },
      );
    }
  }
}

/** A JSON answer indented to be read; any other text as it came. */
function pretty(answer: string): string {
  try {
    return JSON.stringify(JSON.parse(answer), null, 2);
  } catch {
    return answer;
  }
}
