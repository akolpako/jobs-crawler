import { afterNextRender, Component, computed, DOCUMENT, inject, Injector } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { HardRule, ownRule } from './hard-rules';
import { HardRuleRow } from './hard-rule-row';
import { OnboardingAnswers } from './onboarding-answers';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';

/**
 * Page 5: the hard rules in one column of ruled rows. The warning that nothing is rejected without rules is the last
 * thing of the page and keeps its place while there is nothing to say.
 */
@Component({
  selector: 'app-hard-rules-step',
  imports: [HardRuleRow, StepIcon, StepMore],
  template: `
    <header class="head">
      <app-step-icon [page]="5" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body">
      <div class="rules">
        @for (rule of answers.rules(); track $index) {
          <app-hard-rule-row
            [rules]="answers.rules()"
            [at]="$index"
            [scope]="answers.ruleScope()"
            (changed)="change($index, $event)"
            (removed)="remove($index)"
          />
        }
      </div>
      <button type="button" class="btn plus" (click)="add()">{{ w().add }}</button>
      <p class="warn" [class.quiet]="someOn()" aria-live="polite">
        @if (!someOn()) {
          {{ w().none }}
        }
        <span class="keep" aria-hidden="true">{{ w().none }}</span>
      </p>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .rules {
      display: flex;
      flex-direction: column;
      border-bottom: 1px solid var(--line);
    }
    .plus {
      align-self: flex-start;
      min-height: 32px;
      padding: 8px 16px;
    }
    @media (max-width: 899px) {
      .plus {
        min-height: 40px;
      }
    }
    .warn {
      display: grid;
    }
    .warn > * {
      grid-area: 1 / 1;
    }
    .warn .keep {
      visibility: hidden;
    }
    .warn.quiet {
      visibility: hidden;
    }
  `,
})
export class HardRulesStep {
  private readonly t = inject(I18n).t;
  private readonly document = inject(DOCUMENT);
  private readonly injector = inject(Injector);
  protected readonly answers = inject(OnboardingAnswers);
  protected readonly w = computed(() => this.t().onboarding.rules);
  protected readonly someOn = computed(() => this.answers.rules().some((r) => r.on));

  protected change(at: number, change: Partial<HardRule>): void {
    this.answers.setRules(
      this.answers.rules().map((rule, i) => (i === at ? { ...rule, ...change } : rule)),
    );
  }

  protected remove(at: number): void {
    this.answers.setRules(this.answers.rules().filter((_, i) => i !== at));
    afterNextRender(
      () => this.document.querySelector<HTMLElement>('app-hard-rules-step .plus')?.focus(),
      { injector: this.injector },
    );
  }

  /** A new own rule opens with its name selected, so typing replaces it. */
  protected add(): void {
    const at = this.answers.rules().length;
    this.answers.setRules([...this.answers.rules(), ownRule(this.w().ownName)]);
    afterNextRender(() => this.document.querySelector<HTMLInputElement>(`#rn-${at}`)?.select(), {
      injector: this.injector,
    });
  }
}
