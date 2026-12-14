import { Component, computed, effect, inject } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { SourceConfig } from '../api/source';
import { I18n } from '../i18n/i18n';
import { SiteBadge } from '../shared/site-badge/site-badge';
import { andList, byCode, countryName, CountryPreset, covers } from './country-presets';
import { OnboardingAnswers } from './onboarding-answers';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { Tip } from '../shared/tip/tip';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';

/** The zone of the browser, which the write sends and the schedule runs in; empty leaves it to the server. */
export function browserZone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || '';
}

/** The browser's zone; without one, the zone of the first chosen country with a preset, as the server takes it. */
export function scheduleZone(
  browser: string,
  presets: readonly Pick<CountryPreset, 'code' | 'zone'>[],
  countries: readonly string[],
): string {
  if (browser) return browser;
  const first = byCode(countries).find((code) => presets.some((p) => p.code === code));
  return presets.find((p) => p.code === first)?.zone ?? 'UTC';
}

interface SiteView {
  readonly id: string;
  readonly name: string;
  readonly letter: string | null;
  readonly color: string | null;
  readonly reach: string;
  readonly terms: string | null;
  readonly limits: string;
  readonly on: boolean;
}

/**
 * Page 7: the sources with an adapter, each off until the user switches it on, and the daily schedule. A switch flips
 * in place; the warning without sites keeps its place while a site is on.
 */
@Component({
  selector: 'app-sites-step',
  imports: [LoadProblem, SiteBadge, StepIcon, StepMore, Tip],
  template: `
    <header class="head">
      <app-step-icon [page]="7" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body">
      @if (sources.error()) {
        <app-load-problem [text]="w().loadFailed" (retried)="sources.reload()" />
      } @else if (sources.isLoading()) {
        <p class="note" role="status">{{ t().common.loading }}</p>
      } @else {
        @for (site of sites(); track site.id) {
          <div class="src" [class.on]="site.on">
            <app-site-badge
              class="letter"
              [letter]="site.letter"
              [color]="site.color"
              [name]="site.name"
            />
            <b>{{ site.name }}</b>
            <span class="reach" [appTip]="site.limits" tipReach>{{ site.reach }}</span>
            @if (site.terms) {
              <a
                class="terms"
                [href]="site.terms"
                target="_blank"
                rel="noopener"
                [attr.aria-label]="w().termsOf(site.name)"
                >{{ w().terms }}</a
              >
            }
            <label class="switch">
              <input
                type="checkbox"
                role="switch"
                [checked]="site.on"
                [attr.aria-label]="w().collectFrom(site.name)"
                (change)="toggle(site.id, $event)"
              />
              {{ w().collect }}
            </label>
          </div>
        } @empty {
          <p class="note">{{ w().noSources }}</p>
        }
        <div class="sched">
          <label class="switch">
            <input
              type="checkbox"
              role="switch"
              [checked]="answers.schedule()"
              (change)="answers.change(answers.schedule, checked($event))"
            />
            {{ w().schedule }}
          </label>
          <span class="zone">{{ w().zone(zone()) }}</span>
        </div>
        <p class="warn" [class.quiet]="answers.sites().length > 0">{{ w().none }}</p>
      }
    </div>
  `,
  styleUrls: ['./step.css', './switch.css'],
  styles: `
    .src {
      display: grid;
      grid-template-columns: auto minmax(0, 1fr) auto auto;
      grid-template-areas: 'letter name terms switch' 'letter reach terms switch';
      align-items: center;
      gap: 0 16px;
      padding: 12px 16px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
    }
    .src.on {
      border-color: var(--accent-line);
      background: var(--accent-soft);
    }
    .src.on > b {
      color: var(--accent-strong);
    }
    .letter {
      grid-area: letter;
      align-self: start;
      margin-top: 4px;
    }
    .src > b {
      grid-area: name;
      font-size: var(--t-head);
      font-weight: 500;
    }
    .reach {
      grid-area: reach;
      justify-self: start;
      border-radius: var(--r-s);
      cursor: default;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .src > .switch {
      grid-area: switch;
    }
    .terms {
      grid-area: terms;
      display: inline-flex;
      align-items: center;
      min-height: 32px;
      color: var(--muted);
      font-size: var(--t-body);
      text-decoration: underline;
      text-decoration-color: var(--line-strong);
      text-underline-offset: 3px;
    }
    .terms:hover {
      color: var(--text);
      text-decoration-color: currentColor;
    }
    @media (max-width: 640px) {
      .src {
        grid-template-columns: auto minmax(0, 1fr) auto;
        grid-template-areas: 'letter name switch' 'letter reach terms';
      }
      .terms {
        min-height: 44px;
      }
      .reach {
        display: inline-flex;
        align-items: center;
        min-height: 40px;
      }
    }
    .sched {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 4px 12px;
      padding-top: 16px;
      border-top: 1px solid var(--line);
    }
    .zone {
      color: var(--faint);
      font-size: var(--t-meta);
    }
    .warn.quiet {
      visibility: hidden;
    }
  `,
})
export class SitesStep {
  private readonly i18n = inject(I18n);
  protected readonly answers = inject(OnboardingAnswers);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.sites);
  protected readonly sources = inject(JobsApi).sources();
  /** The zone the schedule runs in: the browser's, or the one the server takes when the browser gives none. */
  protected readonly zone = computed(() =>
    scheduleZone(browserZone(), this.answers.presets.value(), this.answers.countries()),
  );

  constructor() {
    effect(() => {
      if (this.sources.hasValue()) this.answers.knowSites(this.sources.value());
    });
  }

  protected readonly sites = computed<readonly SiteView[]>(() => {
    const on = this.answers.sites();
    const countries = this.answers.countries();
    return this.sources
      .value()
      .filter((source) => source.adapter && covers(source, countries))
      .map((source) => ({
        id: source.id,
        name: source.badge?.name ?? source.id,
        letter: source.badge?.letter ?? null,
        color: source.badge?.color ?? null,
        reach: this.reach(source),
        terms: source.termsUrl,
        limits: this.w().limits(source.limits.requestsPerDay, source.limits.minIntervalMinutes),
        on: on.includes(source.id),
      }));
  });

  protected toggle(id: string, event: Event): void {
    const rest = this.answers.sites().filter((site) => site !== id);
    this.answers.change(this.answers.sites, checked(event) ? [...rest, id] : rest);
  }

  protected checked(event: Event): boolean {
    return checked(event);
  }

  private reach(source: SourceConfig): string {
    const language = this.i18n.language();
    const name = (code: string) => countryName(code, language);
    if (!source.countries.length) {
      return this.w().world(this.answers.countries().map(name));
    }
    return this.w().only(andList(source.countries.map(name), language));
  }
}

function checked(event: Event): boolean {
  return (event.target as HTMLInputElement).checked;
}
