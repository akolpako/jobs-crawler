import { Component, computed, inject, input, output } from '@angular/core';
import { StageWorker } from '../../api/model';
import { I18n } from '../../i18n/i18n';

/** Who does a whole stage: models over the API or the `/jobs` skill. */
@Component({
  selector: 'app-stage-worker',
  template: `
    @if (worker() === 'agent') {
      <p>
        {{ w().run }} <code>{{ command() }}</code> {{ w().inClaudeCode }}
      </p>
    }
    <div
      class="seg"
      role="group"
      [class.changed]="changed()"
      [attr.aria-label]="w().worksWith[stage()]"
    >
      <button type="button" [attr.aria-pressed]="worker() === 'api'" (click)="pick('api')">
        {{ w().byApi }}
      </button>
      <button type="button" [attr.aria-pressed]="worker() === 'agent'" (click)="pick('agent')">
        {{ w().skill }}
      </button>
    </div>
  `,
  styleUrl: './seg.css',
  styles: `
    :host {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: flex-end;
      gap: 8px 16px;
      min-height: 48px;
      padding-bottom: 8px;
      border-bottom: 1px solid var(--line);
    }
    p {
      flex: 1;
      margin: 0;
      color: var(--muted);
    }
    code {
      padding: 0;
      border: 0;
      background: none;
      color: var(--text);
      font-family: var(--font-num);
    }
    @media (max-width: 899.98px) {
      :host {
        justify-content: flex-start;
      }
      p {
        flex-basis: 100%;
      }
    }
  `,
})
export class StageWorkerSwitch {
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().settings.aiPlan);

  readonly stage = input.required<'evaluate' | 'prepare'>();
  readonly worker = input.required<StageWorker>();
  /** It differs from the stored one. */
  readonly changed = input(false);
  readonly picked = output<StageWorker>();

  protected readonly command = computed(() => `/jobs ${this.stage()}`);

  protected pick(worker: StageWorker): void {
    if (worker !== this.worker()) this.picked.emit(worker);
  }
}
