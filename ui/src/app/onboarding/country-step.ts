import { Component, computed, inject } from '@angular/core';
import { I18n } from '../i18n/i18n';
import { byCode, countryName } from './country-presets';
import { OnboardingAnswers } from './onboarding-answers';
import { StepIcon } from './step-icon';

/**
 * Page 2: the countries, one tile for each country with a preset, by code. Several may be chosen; a choice moves
 * nothing on the page.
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
      @if (presets.error()) {
        <div class="load-error" role="alert">
          <h2>{{ w().loadFailed }}</h2>
          <p>{{ t().problem.unreachable }}</p>
          <button type="button" class="btn" (click)="presets.reload()">
            {{ t().common.retry }}
          </button>
        </div>
      } @else if (presets.isLoading()) {
        <p class="note" role="status">{{ t().common.loading }}</p>
      } @else {
        <div class="tiles" role="group" [attr.aria-label]="w().label">
          @for (tile of tiles(); track tile.code) {
            <button
              type="button"
              class="tile country"
              [class.on]="tile.on"
              [attr.aria-pressed]="tile.on"
              (click)="toggle(tile.code)"
            >
              <span
                ><b>{{ tile.name }}</b
                >{{ ' ' }}<span class="code">· {{ tile.code }}</span></span
              >
              <svg class="check" viewBox="0 0 24 24" aria-hidden="true">
                <path d="M20 6 9 17l-5-5" />
              </svg>
            </button>
          } @empty {
            <p class="note">{{ w().none }}</p>
          }
        </div>
        <p class="note">{{ w().note }}</p>
      }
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
    .tiles {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .country {
      width: 100%;
      font: inherit;
      color: inherit;
      text-align: left;
      background: transparent;
    }
    .country.on {
      background: var(--accent-soft);
      border-color: var(--accent-line);
    }
    .country.on b {
      color: var(--accent-strong);
    }
    .country:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .country .check {
      visibility: hidden;
    }
    .country.on .check {
      visibility: visible;
    }
    .load-error h2 {
      margin: 0 0 4px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .load-error p {
      margin: 0 0 8px;
      color: var(--muted);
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
  private readonly i18n = inject(I18n);
  private readonly answers = inject(OnboardingAnswers);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.country);
  protected readonly presets = this.answers.presets;
  protected readonly tiles = computed(() => {
    const chosen = this.answers.countries();
    const language = this.i18n.language();
    return byCode(this.presets.value().map((p) => p.code)).map((code) => ({
      code,
      name: countryName(code, language),
      on: chosen.includes(code),
    }));
  });

  protected toggle(code: string): void {
    const chosen = this.answers.countries();
    this.answers.setCountries(
      chosen.includes(code) ? chosen.filter((c) => c !== code) : [...chosen, code],
    );
  }
}
