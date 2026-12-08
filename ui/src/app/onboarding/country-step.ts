import { Component, computed, inject } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { StepIcon } from './step-icon';

/** The country the app knows so far; the code is the same in every language. */
export const COUNTRY = 'CH';

/**
 * Page 2: the country. Only Switzerland is offered, chosen: other countries would promise sites the app does not
 * have.
 */
@Component({
  selector: 'app-country-step',
  imports: [StepIcon],
  template: `
    <header class="head">
      <app-step-icon [page]="2" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <div class="body">
      <div role="radiogroup" [attr.aria-label]="w().label">
        <label class="tile country">
          <input class="sr" type="radio" name="country" [value]="code" checked />
          <span
            ><b>{{ w().switzerland }}</b
            >{{ ' ' }}<span class="code">· {{ code }}</span></span
          >
          <svg class="check" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M20 6 9 17l-5-5" />
          </svg>
        </label>
      </div>
      <p class="note">{{ w().only }}</p>
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .country {
      align-items: center;
      gap: 12px;
      padding: 12px 16px;
    }
    .code {
      color: var(--muted);
      font-family: var(--font-num);
      font-size: var(--t-meta);
    }
    .check {
      width: 18px;
      height: 18px;
      margin-left: auto;
      fill: none;
      stroke: var(--accent);
      stroke-width: 2;
      stroke-linecap: round;
      stroke-linejoin: round;
    }
  `,
})
export class CountryStep {
  private readonly t = inject(I18n).t;
  protected readonly w = computed(() => this.t().onboarding.country);
  protected readonly code = COUNTRY;
}
