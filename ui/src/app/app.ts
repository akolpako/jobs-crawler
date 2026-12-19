import { Component, computed, inject } from '@angular/core';
import { NavigationEnd, ResolveEnd, Router, RouterOutlet } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { filter, map } from 'rxjs';
import { CompanyLogos } from './api/company-logos';
import { PipelineStore } from './pipeline/pipeline-store';
import { STAGE_KEYS } from './pipeline/stage-views';
import { Catalog, en } from './i18n/en';
import { I18n } from './i18n/i18n';
import { injectPath } from './routing/current-url';
import { Confirm } from './shared/confirm/confirm';
import { Confirmation } from './shared/confirm/confirmation';
import { Pipeline } from './shell/pipeline/pipeline';
import { Rail, RailItem } from './shell/rail/rail';

/** The shell, except on Onboarding: the rail, the strip of stages on every screen but Digest, the screen and the open question. */
@Component({
  imports: [RouterOutlet, Rail, Pipeline, Confirm],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  protected readonly pipeline = inject(PipelineStore);
  protected readonly confirmation = inject(Confirmation);
  private readonly router = inject(Router);
  private readonly path = injectPath();
  protected readonly t = inject(I18n).t;

  constructor() {
    inject(CompanyLogos).load();
  }

  /** Moves the focus to the screen; the link's own `#main` would make the router leave it. */
  protected skipToMain(event: Event): void {
    event.preventDefault();
    document.getElementById('main')?.focus();
  }

  /** Opens the screen a link of the question names, once the question is answered. */
  protected follow(path: string): void {
    void this.router.navigateByUrl(path);
  }

  /** Settings carries what waits for the user there: the places to mark or merge and the proposals to answer. */
  protected readonly menu = computed<readonly RailItem[]>(() => {
    const places = this.pipeline.placesWaiting();
    const proposals = this.pipeline.proposalsWaiting();
    const t = this.t();
    return [
      { id: 'digest', label: t.screens.digest, link: '/digest', icon: 'digest' },
      { id: 'companies', label: t.screens.companies, link: '/companies', icon: 'companies' },
      {
        id: 'settings',
        label: t.screens.settings,
        link: '/settings',
        icon: 'settings',
        bottom: true,
        count: places + proposals,
        countWords: waitingWords(places, proposals, t.shell),
      },
    ];
  });

  /**
   * The first segment of the address being opened, known before its page is activated, so the strip and the page
   * come in one pass; `null` before the first navigation, when the address is `/` whatever the screen will be.
   * Until then the frame is drawn but not shown: a rail drawn before Onboarding takes it away would move the page.
   */
  protected readonly target = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof ResolveEnd),
      map(
        (event) =>
          event.urlAfterRedirects
            .split(/[?#]/)[0]
            .split('/')
            .find((part) => part !== '') ?? '',
      ),
    ),
    { initialValue: null },
  );
  private readonly screen = computed(() => this.target() ?? this.path()[0] ?? '');
  protected readonly stage = computed(() =>
    (STAGE_KEYS as string[]).includes(this.screen()) ? this.screen() : null,
  );
  protected readonly railItem = computed(() =>
    this.menu().some((item) => item.id === this.screen()) ? this.screen() : null,
  );
  /**
   * Onboarding is a screen of its own: no rail, no strip. The shell goes before its route is activated, so it is gone
   * when its page comes, and comes back only once the next screen is in place, not around Onboarding while that screen
   * loads.
   */
  protected readonly onboarding = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof ResolveEnd || event instanceof NavigationEnd),
      map((event) => ({
        onboarding: event.urlAfterRedirects.startsWith('/onboarding'),
        arrived: event instanceof NavigationEnd,
      })),
      filter(({ onboarding, arrived }) => onboarding || arrived),
      map(({ onboarding }) => onboarding),
    ),
    { initialValue: false },
  );
  /**
   * Digest shows the same flow large and has no strip. None before the first screen is known either: a strip drawn
   * for `/` and taken away for Digest would move the whole shell as the page loads.
   */
  protected readonly strip = computed(
    () => this.target() !== null && this.screen() !== 'digest' && !this.onboarding(),
  );
}

/** "6 wait for you: 4 places, 2 proposals": only the parts that wait. */
export function waitingWords(
  places: number,
  proposals: number,
  words: Catalog['shell'] = en.shell,
): string {
  const parts = [
    ...(places > 0 ? [words.places(places)] : []),
    ...(proposals > 0 ? [words.proposals(proposals)] : []),
  ];
  return words.waiting(places + proposals, parts.join(', '));
}
