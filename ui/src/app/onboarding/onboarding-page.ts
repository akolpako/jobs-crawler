import {
  afterNextRender,
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  effect,
  ElementRef,
  inject,
  Injector,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import { JobsApi } from '../api/jobs-api';
import { I18n } from '../i18n/i18n';
import { Language, preferredLanguage } from '../i18n/language';
import { PAGE_LOAD } from '../routing/stale-build';
import { Imported, RELOAD_MS } from '../settings/archive-import/archive-import';
import { Confirmation } from '../shared/confirm/confirmation';
import { SpiderPose } from '../shared/spider/spider';
import { CountryStep } from './country-step';
import { HardRulesStep } from './hard-rules-step';
import { LanguageStep } from './language-step';
import { OnboardingAnswers } from './onboarding-answers';
import { OnboardingGate } from './onboarding-gate';
import { clearDraft, PAGES, readDraft, writeDraft } from './onboarding-draft';
import { CvStep } from './cv-step';
import { EvaluateStep } from './evaluate-step';
import { OnboardingWrite } from './onboarding-write';
import { SitesStep } from './sites-step';
import { SummaryStep, WriteRefusal } from './summary-step';
import { Spider } from '../shared/spider/spider';
import { Tip } from '../shared/tip/tip';
import { PointsStep } from './points-step';
import { SearchWordsStep } from './search-words-step';
import { TitleFilterStep } from './title-filter-step';

/** The pages "Пропустить" may leave as Onboarding proposed them. */
const OPTIONAL: ReadonlySet<number> = new Set([5, 6, 7, 9]);

/** How a page came: from the right on Next, from the left on Back, in place when drawn again. */
type Arrival = '' | 'fwd' | 'back';

/**
 * Onboarding: ten pages outside the shell that end in one write of the settings. The answers live in a draft in the
 * browser until then, so a tab closed midway opens on the same page. The frame holds the steps, the page and the
 * foot; a page says what it needs through its inputs and outputs.
 */
@Component({
  selector: 'app-onboarding-page',
  imports: [
    CountryStep,
    CvStep,
    EvaluateStep,
    HardRulesStep,
    LanguageStep,
    PointsStep,
    SearchWordsStep,
    SitesStep,
    Spider,
    SummaryStep,
    TitleFilterStep,
    Tip,
  ],
  providers: [OnboardingAnswers, OnboardingWrite],
  templateUrl: './onboarding-page.html',
  styleUrl: './onboarding-page.css',
  host: {
    '[attr.data-motion]': "motion ? 'on' : 'off'",
    '(document:click)': 'closeStepsOutside($event.target)',
    '(focusout)': 'closeStepsOutside($event.relatedTarget)',
    '(keydown.escape)': 'closeSteps()',
  },
})
export class OnboardingPage {
  private readonly api = inject(JobsApi);
  private readonly i18n = inject(I18n);
  private readonly gate = inject(OnboardingGate);
  private readonly router = inject(Router);
  private readonly confirmation = inject(Confirmation);
  private readonly pageLoad = inject(PAGE_LOAD);
  private readonly injector = inject(Injector);
  private readonly document = inject(DOCUMENT);
  private readonly storage = globalThis.localStorage;
  private readonly answers = inject(OnboardingAnswers);
  private readonly writer = inject(OnboardingWrite);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding);

  /** The system does not ask for less motion. */
  protected readonly motion = !matches('(prefers-reduced-motion: reduce)');
  protected readonly phone = matches('(max-width: 640px)');
  protected readonly total = PAGES;

  protected readonly page = signal(1);
  /** The farthest page seen: the steps up to it are links. */
  protected readonly reached = signal(1);
  protected readonly arrival = signal<Arrival>('');
  /** Under 960px the names of the steps are a list that the caption opens; the rail always shows them. */
  protected readonly stepsOpen = signal(false);
  private readonly stepsToggle = viewChild<ElementRef<HTMLButtonElement>>('stepsToggle');
  /** Opened from a draft: the line "Продолжаем…" stands above the page until Onboarding starts over. */
  protected readonly resumed = signal(false);
  /** The greeting already turned once, or a language was picked: it stands still. */
  protected readonly greeted = signal(!this.motion);
  protected readonly spiderPose = signal<SpiderPose>('idle');
  protected readonly live = signal('');
  /** The language of the draft or of the browser is loaded: the frame shows in it at once, not first in another. */
  protected readonly ready = signal(false);
  protected readonly vacancies = signal(0);
  /** "Открыть приложение" was pressed and the write is under way. */
  protected readonly saving = signal(false);
  protected readonly refusal = signal<WriteRefusal | null>(null);
  /** The spider of page 10 comes up while the settings are written. */
  protected readonly peek = signal(false);
  private spiderDone: (() => void) | null = null;

  protected readonly steps = computed(() =>
    this.w().names.map((name, i) => {
      const n = i + 1;
      return {
        n,
        name,
        current: n === this.page(),
        seen: n !== this.page() && n <= this.reached(),
      };
    }),
  );
  protected readonly caption = computed(() =>
    this.w().stepOf(this.page(), PAGES, this.w().names[this.page() - 1]),
  );
  /** Why "Дальше" is inactive; page 1 always passes, page 2 needs a country. */
  protected readonly blocker = computed(() => this.answers.blocker(this.page()));
  protected readonly optional = computed(() => OPTIONAL.has(this.page()));
  /** The summary was seen: an earlier page offers the way back to it. */
  protected readonly seenAll = computed(() => this.reached() === PAGES && this.page() < PAGES);
  /** "Дальше" waits for a fix or for the write: it stays in the Tab order and its bubble says why. */
  protected readonly waits = computed(() => !!this.blocker() || this.saving());
  /** What "Пропустить" leaves, while the page passes and is as proposed. */
  protected readonly skipNote = computed(() => {
    const page = this.page();
    if (this.blocker() || this.seenAll() || !this.answers.asProposed(page)) return '';
    const w = this.w();
    const notes: Readonly<Record<number, string>> = {
      5: w.rules.skip,
      6: w.points.skip,
      7: w.sites.skip,
      9: w.cv.skip,
    };
    return notes[page] ?? '';
  });
  protected readonly last = computed(() => this.page() === PAGES);

  private readonly summary = viewChild(SummaryStep);
  private readonly foot = viewChild<ElementRef<HTMLElement>>('foot');
  private readonly pageView = viewChild<ElementRef<HTMLElement>>('pageView');

  constructor() {
    const draft = readDraft(this.storage);
    if (draft) {
      this.page.set(draft.page);
      this.reached.set(draft.reached);
      this.resumed.set(true);
      this.greeted.set(true);
      this.answers.restore(draft.answers ?? null, draft.countries);
    }
    const language = draft?.language ?? preferredLanguage(globalThis.navigator?.languages ?? []);
    void this.i18n.use(language).finally(() => this.ready.set(true));
    this.gate.read().then(
      (status) => this.vacancies.set(status.vacancies),
      () => this.vacancies.set(0),
    );
    this.keepFootClear();
    effect(() => {
      if (this.answers.changes() === 0) return;
      untracked(() => this.save(this.i18n.language()));
    });
  }

  protected go(to: number, arrival: Arrival): void {
    if (to < 1 || to > PAGES || to === this.page()) return;
    if (to > this.page() && this.blocker()) return;
    if (this.page() === 1) this.greeted.set(true);
    this.spiderPose.set('idle');
    this.stepsOpen.set(false);
    this.answers.typed.set({});
    this.page.set(to);
    this.reached.update((reached) => Math.max(reached, to));
    this.arrival.set(arrival);
    this.save(this.i18n.language());
    this.live.set(this.w().live(to, PAGES, this.w().names[to - 1]));
    afterNextRender(
      () => {
        this.slideIn(arrival);
        this.document.getElementById('ob-h')?.focus({ preventScroll: true });
        globalThis.scrollTo?.(0, 0);
      },
      { injector: this.injector },
    );
  }

  protected step(to: number, event: Event): void {
    event.preventDefault();
    this.go(to, to > this.page() ? 'fwd' : 'back');
  }

  protected toggleSteps(): void {
    this.stepsOpen.update((open) => !open);
  }

  protected closeSteps(): void {
    if (!this.stepsOpen()) return;
    this.stepsOpen.set(false);
    this.stepsToggle()?.nativeElement.focus();
  }

  /** A click or a Tab that lands elsewhere closes the list and keeps the focus where it went. */
  protected closeStepsOutside(target: EventTarget | null): void {
    const nav = this.stepsToggle()?.nativeElement.parentElement;
    if (target instanceof Node && nav && !nav.contains(target)) this.stepsOpen.set(false);
  }

  /** On page 1 the spider climbs out first, and page 2 comes when it is gone. */
  protected next(): void {
    if (this.waits()) return;
    if (this.last()) {
      void this.finish();
      return;
    }
    if (this.page() === 1) {
      this.spiderPose.set('leave-up');
      return;
    }
    this.go(this.page() + 1, 'fwd');
  }

  /**
   * Writes everything; with motion the spider peeks meanwhile, and Digest opens when both are done. A refusal stays on
   * page 10 and shows no spider.
   */
  protected async finish(to = '/digest'): Promise<void> {
    if (this.saving()) return;
    this.saving.set(true);
    this.refusal.set(null);
    const cvShown = this.summary()?.cvShown() ?? null;
    const peeked = this.motion
      ? new Promise<void>((resolve) => (this.spiderDone = resolve))
      : Promise.resolve();
    if (this.motion) this.peek.set(true);
    const refusal = await this.writer.write(cvShown);
    if (refusal) {
      this.peek.set(false);
      this.spiderDone = null;
      this.saving.set(false);
      this.refusal.set(refusal);
      return;
    }
    await peeked;
    await this.openApp(to);
  }

  protected peeked(): void {
    this.peek.set(false);
    this.spiderDone?.();
    this.spiderDone = null;
  }

  /** The settings are there: the draft goes and the app opens, on Digest, in the language of Onboarding. */
  protected async openApp(to = '/digest'): Promise<void> {
    clearDraft(this.storage);
    this.gate.finished();
    await this.router.navigateByUrl(to);
  }

  protected spiderGone(pose: SpiderPose): void {
    if (pose === 'leave-up' && this.page() === 1) this.go(2, 'fwd');
  }

  protected pick(language: Language): void {
    this.greeted.set(true);
    this.save(language);
    void this.i18n.use(language);
  }

  /** "Импортировать конфигурацию" of the top: page 1, where the import is, with the focus on its button. */
  protected openImport(event: Event): void {
    event.preventDefault();
    this.go(1, 'back');
    afterNextRender(() => this.document.getElementById('archive-file')?.focus(), {
      injector: this.injector,
    });
  }

  protected async restart(): Promise<void> {
    const q = this.w().restartQuestion;
    if (!(await this.confirmation.ask({ title: q.title, text: q.text, confirm: q.confirm })))
      return;
    this.resumed.set(false);
    this.reached.set(1);
    this.answers.restore(null);
    this.go(1, 'back');
    clearDraft(this.storage);
    await this.i18n.use(preferredLanguage(globalThis.navigator?.languages ?? []));
    this.live.set(this.w().live(1, PAGES, this.w().names[0]));
  }

  /**
   * An imported configuration holds settings: the draft goes and Digest opens in the language of the archive. A whole
   * database loads the app anew, as after an import in Settings.
   */
  protected async imported({ result }: Imported): Promise<void> {
    clearDraft(this.storage);
    this.gate.finished();
    if (result.scope === 'full') {
      setTimeout(() => this.pageLoad('/digest'), RELOAD_MS);
      return;
    }
    try {
      await this.i18n.use((await this.api.readSettings()).language);
    } finally {
      await this.router.navigateByUrl('/digest');
    }
  }

  /** The new page slides in 24px from the side it comes from, with a fade; nothing moves without motion. */
  private slideIn(arrival: Arrival): void {
    if (!this.motion || arrival === '') return;
    const from = arrival === 'fwd' ? 24 : -24;
    this.pageView()?.nativeElement.animate?.(
      [
        { opacity: 0, transform: `translateX(${from}px)` },
        { opacity: 1, transform: 'none' },
      ],
      { duration: 240, easing: 'cubic-bezier(0.22, 1, 0.36, 1)' },
    );
  }

  private save(language: Language): void {
    writeDraft(this.storage, {
      page: this.page(),
      reached: this.reached(),
      language,
      countries: this.answers.countries(),
      answers: this.answers.snapshot(),
    });
  }

  /** A control reached with Tab scrolls out from under the foot, which sticks to the bottom (WCAG 2.4.11). */
  private keepFootClear(): void {
    const root = this.document.documentElement;
    const observer =
      typeof ResizeObserver === 'undefined'
        ? null
        : new ResizeObserver(([entry]) => {
            root.style.scrollPaddingBottom = `${Math.ceil(entry.contentRect.height) + 8}px`;
          });
    effect(() => {
      const foot = this.foot();
      if (foot) observer?.observe(foot.nativeElement);
    });
    inject(DestroyRef).onDestroy(() => {
      observer?.disconnect();
      root.style.removeProperty('scroll-padding-bottom');
    });
  }
}

function matches(query: string): boolean {
  return globalThis.matchMedia?.(query).matches ?? false;
}
