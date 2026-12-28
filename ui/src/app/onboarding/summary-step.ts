import { Component, computed, inject, input, output } from '@angular/core';
import { httpResource } from '@angular/common/http';
import { JobsApi } from '../api/jobs-api';
import { ModelOptions } from '../api/model';
import { SourceConfig } from '../api/source';
import { I18n } from '../i18n/i18n';
import { OWN_NAMES } from '../i18n/language';
import { isReady } from '../settings/ai/task-models';
import { StageKey, StagePicture } from '../shared/stage-picture/stage-picture';
import { andList, countryName, covers } from './country-presets';
import { ruleName } from './hard-rules';
import { OnboardingAnswers } from './onboarding-answers';
import { canEvaluate, cvRecipient, onboardingPlan, stagesOf, usedTier } from './onboarding-ai';
import { Point, pointShort, pointText } from './points';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StepIcon } from './step-icon';

/** Why the write did not go through: the server's phrase and the page of its part, or settings that exist already. */
export type WriteRefusal =
  | { readonly kind: 'part'; readonly text: string; readonly page: number | null }
  | { readonly kind: 'conflict' };

const STAGES: readonly StageKey[] = ['collect', 'evaluate', 'review', 'prepare', 'applied'];

/** How many items of a list a row names before it counts the rest. */
const LISTED = 5;
/** Between the items of a list, not a comma: a name may hold one. The dot never starts a line. */
const SEPARATOR = '\u00a0· ';

interface SummaryRow {
  readonly name: string;
  readonly value: string;
  readonly page: number;
}

/**
 * Page 10: the five stages, what will not work as chosen, and the summary of the answers with a way back to each
 * page. What will not work is a problem with the button that fixes it, and its row of the summary is left out. The
 * write itself is "Открыть приложение" in the foot; its refusal stands on top.
 */
@Component({
  selector: 'app-summary-step',
  imports: [LoadProblem, StagePicture, StepIcon],
  template: `
    <header class="head">
      <app-step-icon [page]="10" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    @if (!loading()) {
      <div class="body split">
        @if (refusal(); as refused) {
          @if (refused.kind === 'conflict') {
            <app-load-problem
              kind="warn"
              [label]="t().digest.attention"
              [text]="w().conflict"
              [fix]="w().openApp"
              (retried)="openApp.emit()"
            />
          } @else {
            <app-load-problem
              [text]="w().notSaved(refused.text)"
              [fix]="refused.page ? names()[refused.page - 1] : ''"
              (retried)="refused.page && goTo.emit(refused.page)"
            />
          }
        }
        @if (models.error() || plan.error()) {
          <app-load-problem [text]="w().aiFailed" (retried)="reloadAi()" />
        }
        @if (sources.error()) {
          <app-load-problem [text]="t().onboarding.sites.loadFailed" (retried)="sources.reload()" />
        }
        @if (lacks().length) {
          <div class="lacks">
            @for (lack of lacks(); track lack.text) {
              <app-load-problem
                kind="warn"
                quiet
                [label]="t().digest.attention"
                [text]="lack.text"
                [fix]="lack.fix"
                [stacked]="lack.page === null"
                (retried)="fix(lack.page)"
              />
            }
          </div>
        }
        <ol class="stages">
          @for (stage of stages(); track stage.key) {
            <li>
              <span class="tile"><app-stage-picture [key]="stage.key" /></span>
              <span
                ><b>{{ t().pipeline.stages[stage.key] }}</b
                ><span class="cap">{{ stage.phrase }}</span></span
              >
            </li>
          }
        </ol>
        <ul class="sum aside">
          @for (row of rows(); track row.name) {
            <li>
              <span
                >{{ row.name }}: <span class="n">{{ row.value }}</span></span
              >
              <a
                href="/onboarding"
                [attr.aria-label]="w().changeOf(row.name)"
                (click)="go(row.page, $event)"
                >{{ w().change }}</a
              >
            </li>
          }
        </ul>
      </div>
      @if (cvTo(); as provider) {
        <p class="note">{{ w().cvSent(provider) }}</p>
      }
    }
  `,
  styleUrls: ['./step.css'],
  styles: `
    .stages {
      display: flex;
      flex-direction: column;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .stages li {
      position: relative;
      display: flex;
      align-items: center;
      gap: 16px;
      padding: 8px 0;
    }
    .stages li:not(:last-child)::after {
      content: '';
      position: absolute;
      left: 28px;
      top: 64px;
      width: 1px;
      height: 16px;
      background: var(--line-strong);
    }
    .stages .tile {
      display: grid;
      place-items: center;
      flex: none;
      width: 56px;
      height: 56px;
      cursor: default;
    }
    .stages b {
      font-weight: 500;
    }
    .cap {
      display: block;
      color: var(--muted);
      font-size: var(--t-body);
    }
    .sum {
      margin: 0;
      padding: 0;
      list-style: none;
      border-top: 1px solid var(--line);
    }
    .sum li {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: start;
      gap: 0 12px;
      padding: 8px 0;
      border-bottom: 1px solid var(--line);
      font-size: var(--t-body);
    }
    /* The first line of a value stands level with "Change", however many lines follow. */
    .sum li > span {
      padding-block: calc((32px - 1lh) / 2);
      overflow-wrap: anywhere;
    }
    .sum a {
      display: inline-flex;
      align-items: center;
      min-height: 32px;
    }
    .sum .n {
      font-variant-numeric: tabular-nums;
    }
    .lacks {
      display: flex;
      flex-direction: column;
    }
    @media (max-width: 899px) {
      .sum li > span {
        padding-block: calc((44px - 1lh) / 2);
      }
      .sum a {
        min-height: 44px;
      }
    }
  `,
})
export class SummaryStep {
  protected readonly answers = inject(OnboardingAnswers);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.finish);
  protected readonly names = computed(() => this.t().onboarding.names);

  readonly refusal = input<WriteRefusal | null>(null);
  /** A link to an earlier page. */
  readonly goTo = output<number>();
  /** The settings exist already: the app opens. */
  readonly openApp = output();
  /** Onboarding ends and Settings → AI opens: the models are chosen there, which needs the settings. */
  readonly finishToAi = output();

  private readonly api = inject(JobsApi);
  /** Read unless the agent is chosen: an untouched choice keeps what is stored. */
  protected readonly plan = this.api.modelPlan(() => this.answers.chosenMode() !== 'agent');
  /** Who will do Evaluate and Prepare; `null` until the stored plan says. */
  private readonly workers = computed(() =>
    stagesOf(this.answers.chosenMode(), this.plan.hasValue() ? this.plan.value() : null),
  );
  /** The models are read only when the app does a stage. */
  private readonly inApp = computed(() => {
    const workers = this.workers();
    return !!workers && (workers.evaluate === 'api' || workers.prepare === 'api');
  });
  protected readonly models = this.api.modelOptions(() => this.inApp());
  /** What will be stored for the AI tasks; `null` until it is known or when the agent does both stages. */
  private readonly planned = computed(() => {
    if (!this.inApp() || !this.models.hasValue() || !this.plan.hasValue()) return null;
    const options = this.models.value();
    const draft = onboardingPlan(options, this.plan.value(), this.answers.snapshot());
    const works = draft.evaluate === 'api' ? canEvaluate(options, draft) : null;
    return { options, draft, works };
  });
  /** The name of the provider that gets the CV once Onboarding ends. */
  protected readonly cvTo = computed(() => {
    const planned = this.planned();
    if (!planned || !this.answers.cvFile()) return null;
    const answers = this.answers.snapshot();
    return cvRecipient(planned.options, this.plan.value()!, answers)?.name ?? null;
  });
  private readonly loading = computed(
    () => this.models.isLoading() || this.plan.isLoading() || this.sources.isLoading(),
  );
  /** The provider the page names above the finish button; the CV is sent for review to no other. */
  readonly cvShown = computed(() => (this.loading() ? null : this.cvTo()));
  /** Read for the names of the chosen sites; none chosen, nothing to name. */
  protected readonly sources = httpResource<SourceConfig[]>(
    () => (this.answers.sites().length ? '/api/sources' : undefined),
    { defaultValue: [] },
  );
  /** The chosen sites by name, in the order of page 7. */
  private readonly siteNames = computed(() => {
    if (!this.sources.hasValue()) return [];
    const chosen = this.answers.sites();
    const countries = this.answers.countries();
    return this.sources
      .value()
      .filter((s) => s.adapter && covers(s, countries) && chosen.includes(s.id))
      .map((s) => s.badge?.name ?? s.id);
  });

  protected readonly stages = computed(() => {
    const p = this.w().phrases;
    return STAGES.map((key) => ({
      key,
      phrase: key === 'evaluate' ? this.evaluatePhrase() : p[key],
    }));
  });

  private evaluatePhrase(): string {
    const p = this.w().phrases;
    const worker = this.workers()?.evaluate;
    if (!worker) return '';
    return worker === 'api' ? p.evaluateApp : p.evaluateAgent;
  }

  protected readonly lacks = computed(() => {
    const w = this.w();
    /** `page` is where the fix is; `null` for Settings → AI. */
    const lacks: { text: string; fix: string; page: number | null }[] = [];
    if (!this.answers.sites().length) lacks.push({ text: w.lackSites, fix: w.fixSites, page: 7 });
    const planned = this.planned();
    if (planned?.works === false) lacks.push(this.evaluationLack(planned.options));
    return lacks;
  });

  /** With a key there, of whichever provider, what is missing is a model for the tasks. */
  private evaluationLack(options: ModelOptions) {
    const w = this.w();
    if (!options.providers.some(isReady)) return { text: w.lackKey, fix: w.fixKey, page: 8 };
    return { text: w.lackModels, fix: w.fixModels, page: null };
  }

  protected fix(page: number | null): void {
    if (page === null) this.finishToAi.emit();
    else this.goTo.emit(page);
  }

  protected readonly rows = computed<readonly SummaryRow[]>(() => [
    ...this.wordRows(),
    ...this.criteriaRows(),
    ...this.sourceRows(),
    ...this.lastRows(),
  ]);

  /** Pages 1 to 4. */
  private wordRows(): SummaryRow[] {
    const pages = this.names();
    const filter = this.t().onboarding.titleFilter;
    const a = this.answers;
    const language = this.i18n.language();
    const countries = a.countries().map((code) => countryName(code, language));
    return [
      { name: pages[0], value: OWN_NAMES[language], page: 1 },
      { name: this.w().rows.countries, value: andList(countries, language), page: 2 },
      { name: pages[2], value: this.listed(a.keywords()), page: 3 },
      { name: filter.need, value: this.listed(a.pass()), page: 4 },
      { name: filter.stop, value: this.listed(a.fail()), page: 4 },
    ];
  }

  /** Pages 5 and 6: what is on, by name. */
  private criteriaRows(): SummaryRow[] {
    const o = this.t().onboarding;
    const rules = this.answers.rules().filter((r) => r.on);
    const points = this.answers.points();
    return [
      {
        name: this.w().rows.rules,
        value: this.listed(rules.map((r) => ruleName(r, o.rules))),
        page: 5,
      },
      { name: o.points.plus, value: this.listed(this.pointNames(points.plus)), page: 6 },
      { name: o.points.minus, value: this.listed(this.pointNames(points.minus)), page: 6 },
    ];
  }

  /** Page 7: nothing while no site is chosen. */
  private sourceRows(): SummaryRow[] {
    const sites = this.siteNames();
    if (!sites.length) return [];
    const schedule = this.answers.schedule()
      ? this.t().collect.schedule.daily('07:00')
      : this.w().manual;
    return [
      { name: this.names()[6], value: this.listed(sites), page: 7 },
      { name: this.w().rows.collection, value: schedule, page: 7 },
    ];
  }

  /** Pages 8 and 9. */
  private lastRows(): SummaryRow[] {
    const w = this.w();
    const r = w.rows;
    const a = this.answers;
    const rows = this.workerRows();
    const planned = this.planned();
    if (planned?.works) {
      const tier = usedTier(planned.draft);
      const models = tier ? this.t().settings.ai.tiers[tier] : w.ownModels;
      rows.push({ name: r.key, value: w.yes, page: 8 });
      rows.push({ name: r.models, value: models, page: 8 });
    }
    const cv = a.cv() === 'file' && !!a.cvFile();
    rows.push({ name: r.cv, value: cv ? w.chosen : w.no, page: 9 });
    return rows;
  }

  /** Who evaluates, and who prepares when that is someone else. */
  private workerRows(): SummaryRow[] {
    const workers = this.workers();
    if (!workers) return [];
    const w = this.w();
    const row = (name: string, worker: string) => ({
      name,
      value: worker === 'api' ? w.whoApp : w.whoAgent,
      page: 8,
    });
    const rows = [row(w.rows.who, workers.evaluate)];
    if (workers.prepare !== workers.evaluate) rows.push(row(w.rows.prepare, workers.prepare));
    return rows;
  }

  /** An own point has no name of its own: it is named by its text. */
  private pointNames(points: readonly Point[]): string[] {
    const words = this.t().onboarding.points;
    const tech = this.answers.tech();
    return points
      .filter((p) => p.on)
      .map((p) => (p.key === null ? pointText(p, words, tech).trim() : pointShort(p, words)));
  }

  /** Up to {@link LISTED} items in full; of a longer list the first ones and the count of the rest. */
  private listed(items: readonly string[]): string {
    if (!items.length) return this.w().empty;
    const shown = items.slice(0, LISTED).join(SEPARATOR);
    return items.length > LISTED ? `${shown} ${this.w().andMore(items.length - LISTED)}` : shown;
  }

  protected reloadAi(): void {
    this.models.reload();
    this.plan.reload();
  }

  protected go(page: number, event: Event): void {
    event.preventDefault();
    this.goTo.emit(page);
  }
}
