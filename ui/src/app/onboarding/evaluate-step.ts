import { Component, computed, inject, input, output, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { ProviderOption } from '../api/model';
import { I18n } from '../i18n/i18n';
import { toDraft, usersOf } from '../settings/ai/plan-draft';
import { ProviderDialog } from '../settings/ai/provider-dialog';
import { ProviderList } from '../settings/ai/provider-list';
import { connectCommand } from '../settings/ai/skill-dialog';
import { money, sentTo } from '../settings/ai/task-models';
import { StageKey, StagePicture } from '../shared/stage-picture/stage-picture';
import { EvaluationMode, OnboardingAnswers, Tier } from './onboarding-answers';
import { markedTier, offeredProvider, onboardingPlan, stagesOf, tierPrice } from './onboarding-ai';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';
import { AgentConsole } from './agent-console';

/** Where the `/jobs` skill and how to install it are described. */
export const SKILL_URL = 'https://github.com/akolpako/jobs-crawler#the-jobs-skill';

const MODES: readonly EvaluationMode[] = ['agent', 'builtin'];
const APP_STAGES: readonly StageKey[] = ['collect', 'evaluate', 'review'];
const TIERS: readonly Tier[] = ['economy', 'balanced', 'quality'];

/**
 * Page 8: who evaluates. The agent shows a console that plays `/jobs evaluate` and `/jobs prepare` once, and the MCP
 * connection; the built-in evaluation the stages of the app, the provider with its key dialog of Settings → AI and
 * the presets. The key is saved at once and never goes into the draft.
 */
@Component({
  selector: 'app-evaluate-step',
  imports: [
    AgentConsole,
    LoadProblem,
    ProviderDialog,
    ProviderList,
    StagePicture,
    StepIcon,
    StepMore,
  ],
  template: `
    <header class="head">
      <app-step-icon [page]="8" />
      <h1 id="ob-h" tabindex="-1">{{ w().title }}</h1>
    </header>
    <p class="lead">{{ w().lead }}</p>
    <app-step-more [items]="w().info" />
    <div class="body split">
      <div class="mode" role="radiogroup" [attr.aria-label]="w().who">
        @for (mode of modes; track mode) {
          <label [class.on]="shown() === mode">
            <input
              class="sr"
              type="radio"
              name="ob-mode"
              [value]="mode"
              [checked]="shown() === mode"
              (change)="answers.change(answers.chosenMode, mode)"
            />
            {{ w()[mode] }}
          </label>
        }
      </div>
      @if (!shown() && plan.error()) {
        <app-load-problem [text]="t().onboarding.finish.aiFailed" (retried)="plan.reload()" />
      }
      @switch (shown()) {
        @case ('agent') {
          <p class="what">{{ w().agentWhat }}</p>
          <section class="part aside" aria-labelledby="h-ex">
            <h2 id="h-ex">{{ w().inClaude }}</h2>
            <app-agent-console class="con" [lines]="w().console" [still]="still()" />
            <p class="note">
              <a [href]="skillUrl" target="_blank" rel="noopener">{{ w().install }}</a>
            </p>
          </section>
          <section class="part" aria-labelledby="h-set">
            <h2 id="h-set">{{ w().connection }}</h2>
            <p class="small">{{ t().settings.aiPlan.connect.server }}</p>
            <pre>{{ connect }}</pre>
            <button type="button" class="btn" (click)="copy()">
              {{ copied() ? w().copied : w().copy }}
            </button>
          </section>
        }
        @case ('builtin') {
          <p class="what">{{ w().builtinWhat(name()) }}</p>
          <section class="part aside" aria-labelledby="h-ex">
            <h2 id="h-ex">{{ w().inApp }}</h2>
            <ol class="stages" aria-hidden="true">
              @for (stage of appStages; track stage) {
                <li>
                  <span class="tilewrap">
                    <span class="tile" [class.lit]="stage === 'review'"
                      ><app-stage-picture [key]="stage"
                    /></span>
                    @if (stage === 'evaluate') {
                      <span class="run"
                        ><svg viewBox="0 0 12 12"><path d="M2 1 L11 6 L2 11 Z" /></svg
                      ></span>
                    }
                    @if (stage === 'review') {
                      <span class="cntr">3</span>
                    }
                  </span>
                  <b>{{ t().pipeline.stages[stage] }}</b>
                </li>
              }
            </ol>
          </section>
          @if (options.hasValue() && plan.hasValue()) {
            @if (listed(); as listed) {
              <app-provider-list
                [options]="listed"
                [draft]="proposed()"
                [skill]="false"
                [lastUsed]="null"
                (opened)="dialog.set(true)"
              />
            }
            <p class="note" role="status">{{ saved() }}</p>
            <p class="note">
              <button type="button" class="linkish" (click)="later.emit()">{{ w().later }}</button>
            </p>
            <section class="part" aria-labelledby="h-tier">
              <h2 id="h-tier">
                {{ w().models }} ·
                {{ t().settings.aiPlan.total(options.value().estimate.vacancies) }}
              </h2>
              <div class="tiers" role="radiogroup" aria-labelledby="h-tier">
                @for (row of tiers(); track row.tier) {
                  <label [class.on]="row.chosen">
                    <input
                      type="radio"
                      name="ob-tier"
                      [value]="row.tier"
                      [checked]="row.chosen"
                      (change)="pickTier(row.tier)"
                    />
                    {{ t().settings.ai.tiers[row.tier] }}
                    @if (row.tier === 'balanced') {
                      · {{ t().settings.ai.byDefault }}
                    }
                    @if (row.price) {
                      <span class="cost">≈ {{ row.price }}</span>
                    }
                  </label>
                }
              </div>
              @if (tierNeedsKey()) {
                <p class="note">{{ w().tierNeedsKey(name()) }}</p>
              }
              <!-- With a key the provider's row says it itself. -->
              @if (provider()?.hint === null) {
                <p class="note">{{ sent() }}</p>
              }
            </section>
            @if (dialog() && provider(); as provider) {
              <app-provider-dialog
                [provider]="provider"
                [users]="users()"
                (closed)="dialog.set(false)"
                (stored)="keyStored($event)"
                (checked)="reload()"
                (deleted)="keyDeleted()"
              />
            }
          } @else if (options.error() || plan.error()) {
            <app-load-problem [text]="w().modelsFailed" (retried)="reload()" />
          }
        }
      }
    </div>
  `,
  styleUrls: ['./step.css'],
  styles: `
    .mode {
      display: grid;
      grid-template-columns: 1fr 1fr;
      padding: 4px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel-2);
    }
    .mode label {
      position: relative;
      padding: 8px 12px;
      border-radius: var(--r-m);
      color: var(--muted);
      font-size: var(--t-head);
      font-weight: 500;
      text-align: center;
      cursor: pointer;
    }
    .mode label:hover {
      color: var(--text);
    }
    .mode label.on {
      background: var(--accent-soft);
      box-shadow: inset 0 0 0 1px var(--accent-line);
      color: var(--accent-strong);
    }
    .mode label:has(input:focus-visible) {
      outline: 2px solid var(--accent);
      outline-offset: 2px;
    }
    .what {
      margin: 0;
      font-size: var(--t-head);
      text-wrap: pretty;
    }
    .part {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .part > h2 {
      margin: 0;
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .small {
      margin: 0;
      font-size: var(--t-body);
    }
    pre {
      margin: 0;
      padding: 12px 16px;
      border-radius: var(--r-l);
      background: var(--panel-2);
      font: 400 var(--t-meta) / 1.5 var(--font-num);
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
    .part .btn {
      align-self: flex-start;
    }
    .stages {
      display: flex;
      gap: 32px;
      margin: 0;
      padding: 0;
      list-style: none;
    }
    .stages li {
      display: flex;
      flex-direction: column;
      gap: 8px;
      padding: 8px 0 0;
    }
    .tilewrap {
      position: relative;
      flex: none;
    }
    .tilewrap .tile {
      display: grid;
      place-items: center;
      width: 56px;
      height: 56px;
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      cursor: default;
    }
    .tilewrap .tile.lit {
      border-color: var(--accent);
      color: var(--accent);
      box-shadow: 0 0 0 4px var(--accent-soft);
    }
    .run {
      position: absolute;
      right: -9px;
      bottom: -9px;
      display: grid;
      place-items: center;
      width: 30px;
      height: 30px;
      padding-left: 2px;
      border: 3px solid var(--panel);
      border-radius: 50%;
      background: var(--ok);
    }
    .run svg {
      width: 11px;
      height: 11px;
      fill: var(--panel);
    }
    .cntr {
      position: absolute;
      top: -9px;
      right: -9px;
      display: grid;
      place-items: center;
      min-width: 24px;
      height: 24px;
      padding: 0 6px;
      border: 2px solid var(--panel);
      border-radius: var(--r-l);
      background: var(--btn);
      color: #fff;
      font: 500 var(--t-meta) / 1 var(--font-num);
    }
    .stages b {
      font-weight: 500;
    }
    .tiers {
      border: 1px solid var(--line-strong);
      border-radius: var(--r-l);
      overflow: hidden;
    }
    .tiers label {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 12px;
      min-height: 32px;
      padding: 12px 16px;
      border-top: 1px solid var(--line);
      cursor: pointer;
      font-size: var(--t-body);
    }
    .tiers label:first-child {
      border-top: 0;
    }
    .tiers label.on {
      background: var(--accent-soft);
    }
    .tiers input {
      accent-color: var(--accent);
    }
    .cost {
      margin-left: auto;
      color: var(--muted);
      font-size: var(--t-meta);
      white-space: nowrap;
    }
    .linkish {
      padding: 0;
      min-height: 32px;
      border: 0;
      background: none;
      color: var(--accent-strong);
      font: inherit;
      text-decoration: underline;
      cursor: pointer;
    }
    @media (max-width: 899px) {
      .mode label,
      .part .btn,
      .tiers label,
      .linkish,
      .note a {
        min-height: 40px;
      }
      .note a {
        display: inline-flex;
        align-items: center;
      }
    }
  `,
})
export class EvaluateStep {
  protected readonly answers = inject(OnboardingAnswers);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().onboarding.evaluate);
  protected readonly modes = MODES;
  protected readonly appStages = APP_STAGES;
  protected readonly skillUrl = SKILL_URL;
  protected readonly connect = connectCommand(globalThis.location?.origin);
  protected readonly copied = signal(false);

  /** No motion: the console stands on its last frame. */
  readonly still = input(false);

  /** "Ввести ключ позже": the next page. */
  readonly later = output();

  private readonly api = inject(JobsApi);
  /** A signal of its own: a resource reads again whenever what its function reads changes. */
  private readonly planWanted = computed(() => this.answers.chosenMode() !== 'agent');
  /** Read unless the agent is chosen: an untouched choice shows what is stored. */
  protected readonly plan = this.api.modelPlan(() => this.planWanted());
  /** Who evaluates as the page shows it; `null` until the stored plan says. */
  protected readonly shown = computed<EvaluationMode | null>(() => {
    const stored = this.plan.hasValue() ? this.plan.value() : null;
    const stages = stagesOf(this.answers.chosenMode(), stored);
    if (!stages) return null;
    return stages.evaluate === 'agent' ? 'agent' : 'builtin';
  });
  protected readonly options = this.api.modelOptions(() => this.shown() === 'builtin');

  protected readonly dialog = signal(false);
  /** What storing or deleting the key has answered. */
  protected readonly saved = signal('');

  protected readonly provider = computed(() =>
    this.options.hasValue() ? offeredProvider(this.options.value()) : undefined,
  );
  protected readonly name = computed(() => this.provider()?.name ?? '');
  /** The options with the one provider Onboarding offers. */
  protected readonly listed = computed(() => {
    const provider = this.provider();
    if (!provider || !this.options.hasValue()) return null;
    return { ...this.options.value(), providers: [provider] };
  });
  /** The plan as it would be stored with a key: what it sends and to whom. */
  protected readonly proposed = computed(() =>
    onboardingPlan(this.options.value()!, this.plan.value()!, this.answers.snapshot(), true),
  );
  protected readonly users = computed(() => {
    const provider = this.provider();
    return provider ? usersOf(provider.provider, toDraft(this.plan.value()!)) : [];
  });
  protected readonly sent = computed(() => {
    const provider = this.provider();
    if (!provider) return '';
    const words = this.t().settings.aiPlan;
    const sent = sentTo(this.options.value()!, this.proposed(), provider.provider);
    return this.w().sent(provider.name, sent.map((kind) => words.sent[kind]).join(', '));
  });
  /** A preset is stored only with a key, so without one the choice is not kept. */
  protected readonly tierNeedsKey = computed(
    () =>
      this.provider()?.state === 'missing' &&
      this.answers.tier() !== null &&
      this.answers.tier() !== 'balanced',
  );
  protected readonly tiers = computed(() => {
    const options = this.options.value()!;
    const plan = this.plan.value()!;
    const marked = markedTier(plan, this.answers.tier());
    return TIERS.map((tier) => {
      const price = tierPrice(options, plan, tier);
      return { tier, chosen: marked === tier, price: price === null ? '' : money(price) };
    });
  });

  protected reload(): void {
    this.options.reload();
    this.plan.reload();
  }

  protected keyStored(provider: ProviderOption): void {
    this.dialog.set(false);
    const words = this.t().settings.aiPlan.dialog;
    this.saved.set(
      provider.state === 'accepted'
        ? words.saved(provider.name, provider.models.length)
        : words.savedUnchecked(provider.name),
    );
    this.reload();
  }

  protected keyDeleted(): void {
    this.dialog.set(false);
    this.saved.set(this.t().settings.aiPlan.dialog.deleted(this.name()));
    this.reload();
  }

  protected pickTier(tier: Tier): void {
    this.answers.change(this.answers.tier, tier);
  }

  protected async copy(): Promise<void> {
    const clipboard = globalThis.navigator?.clipboard;
    if (!clipboard) return;
    try {
      await clipboard.writeText(this.connect);
      this.copied.set(true);
    } catch {
      this.copied.set(false);
    }
  }
}
