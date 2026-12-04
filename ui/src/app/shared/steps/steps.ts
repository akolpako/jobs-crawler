import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';

const NAMES = ['shortlisted', 'inWork', 'ready', 'applied'] as const;

/** Where the current step is for each status of an application in the pipeline; past the last, all are done. */
const AT: Readonly<Record<string, number>> = {
  shortlisted: 0,
  preparing: 1,
  prepared: 2,
  applied: NAMES.length,
};

/**
 * The steps of an application, Shortlisted, In work, Ready, Applied, by the status alone: the server keeps no checklist
 * of the preparation.
 */
@Component({
  selector: 'app-steps',
  template: `
    <ol class="steps">
      @for (step of steps(); track step.name) {
        <li [class]="step.state" [attr.aria-current]="step.state === 'now' ? 'step' : null">
          <span class="dot" aria-hidden="true">
            @if (step.state === 'done') {
              <svg class="i" viewBox="0 0 24 24"><path d="M20 6 9 17l-5-5" /></svg>
            }
          </span>
          {{ t().shared.steps[step.name] }}
          @if (step.state === 'done') {
            <span class="sr-only">{{ t().shared.steps.done }}</span>
          }
        </li>
      }
    </ol>
  `,
  styles: `
    .steps {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
      margin: 0;
      padding: 0;
      list-style: none;
      font-size: var(--t-body);
      color: var(--faint);
    }
    li {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    li + li::before {
      content: '';
      width: 28px;
      height: 2px;
      margin-right: 2px;
      border-radius: var(--r-s);
      background: var(--line-strong);
    }
    .dot {
      display: grid;
      place-items: center;
      width: 18px;
      height: 18px;
      border-radius: 50%;
      border: 2px solid var(--line-strong);
      background: var(--panel);
    }
    .done {
      color: var(--text);
    }
    .done .dot {
      border-color: var(--btn);
      background: var(--btn);
      color: #fff;
    }
    .done .dot svg {
      width: 10px;
      height: 10px;
      stroke-width: 3;
    }
    li.done + li::before {
      background: var(--btn);
    }
    .now {
      color: var(--accent-strong);
      font-weight: 500;
    }
    .now .dot {
      border-color: var(--accent);
    }
    /* A phone has no room for the lines between the steps. */
    @media (max-width: 599px) {
      .steps {
        gap: 4px 8px;
        font-size: var(--t-meta);
      }
      li {
        gap: 4px;
      }
      li + li::before {
        display: none;
      }
    }
  `,
})
export class Steps {
  protected readonly t = inject(I18n).t;
  /** Status of the vacancy: `shortlisted`, `preparing`, `prepared` or `applied`. */
  readonly status = input.required<string>();

  protected readonly steps = computed(() => {
    const at = AT[this.status()] ?? 0;
    return NAMES.map((name, i) => ({ name, state: i < at ? 'done' : i === at ? 'now' : 'todo' }));
  });
}
