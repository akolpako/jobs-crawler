import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { StepIcon } from './step-icon';

/** A page whose controls are not built yet: its picture and its name, so the frame can be walked through. */
@Component({
  selector: 'app-pending-step',
  imports: [StepIcon],
  template: `
    <header class="head">
      <app-step-icon [page]="page()" />
      <h1 id="ob-h" tabindex="-1">{{ name() }}</h1>
    </header>
  `,
  styleUrls: ['./step.css'],
})
export class PendingStep {
  private readonly t = inject(I18n).t;
  readonly page = input.required<number>();
  protected readonly name = computed(() => this.t().onboarding.names[this.page() - 1]);
}
