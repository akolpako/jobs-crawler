import { Component, computed, inject, input, output, signal } from '@angular/core';
import { httpResource } from '@angular/common/http';
import { ModelChoices, ModelKey, ModelSettings } from '../api/model';
import { usd } from '../api/money';
import { I18n } from '../i18n/i18n';
import { AiKeyCard } from '../settings/ai/ai-key-card';
import { TIERS, tierView } from '../settings/ai/model-choice';
import { StageKey, StagePicture } from '../shared/stage-picture/stage-picture';
import { EvaluationMode, OnboardingAnswers, Tier } from './onboarding-answers';
import { LoadProblem } from '../shared/load-problem/load-problem';
import { StepIcon } from './step-icon';
import { StepMore } from './step-more';
import { AgentConsole } from './agent-console';

/** Where the `/jobs` skill and how to install it are described. */
export const SKILL_URL = 'https://github.com/akolpako/jobs-crawler#the-jobs-skill';

const MODES: readonly EvaluationMode[] = ['agent', 'builtin'];
const APP_STAGES: readonly StageKey[] = ['collect', 'evaluate', 'review'];

/**
 * Page 8: who evaluates. The agent shows a console that plays `/jobs evaluate` and `/jobs prepare` once, and the MCP
 * connection; the built-in evaluation the stages of the app, the key form of Settings → AI and the tiers.
 * The key is saved at once and never goes into the draft.
 */
@Component({
  selector: 'app-evaluate-step',
  imports: [AgentConsole, AiKeyCard, LoadProblem, StagePicture, StepIcon, StepMore],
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
          <label [class.on]="answers.mode() === mode">
            <input
              class="sr"
              type="radio"
              name="ob-mode"
              [value]="mode"
              [checked]="answers.mode() === mode"
              (change)="answers.change(answers.mode, mode)"
            />
            {{ w()[mode] }}
          </label>
        }
      </div>
      @switch (answers.mode()) {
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
            <p class="small">{{ w().mcpWhere }}</p>
            <pre>{{ mcpJson }}</pre>
            <button type="button" class="btn" (click)="copy()">
              {{ copied() ? w().copied : w().copy }}
            </button>
          </section>
        }
        @case ('builtin') {
          <p class="what">{{ w().builtinWhat }}</p>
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
          @if (read()) {
            @if (key.hasValue()) {
              <app-ai-key-card [key]="key.value()" [models]="0" (changed)="key.set($event)" />
            } @else if (key.error()) {
              <app-load-problem [text]="t().problem.unreachable" (retried)="key.reload()" />
            }
            <p class="note">
              <button type="button" class="linkish" (click)="later.emit()">{{ w().later }}</button>
            </p>
            <section class="part" aria-labelledby="h-tier">
              <h2 id="h-tier">{{ w().models }} · {{ t().settings.ai.perHundred }}</h2>
              @if (modelsFailed()) {
                <app-load-problem [text]="w().modelsFailed" (retried)="reloadModels()" />
              }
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
              <p class="note">{{ w().sent }}</p>
            </section>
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
  protected readonly mcpJson = `{"mcpServers": {"jobs": {"type": "http",\n  "url": "${globalThis.location?.origin ?? ''}/mcp"}}}`;
  protected readonly copied = signal(false);

  /** No motion: the console stands on its last frame. */
  readonly still = input(false);

  /** "Ввести ключ позже": the next page. */
  readonly later = output();

  /** The AI settings are read only once the built-in evaluation is chosen. */
  private readonly builtin = computed(() => this.answers.mode() === 'builtin');
  protected readonly key = httpResource<ModelKey>(() =>
    this.builtin() ? '/api/model/key' : undefined,
  );
  private readonly settings = httpResource<ModelSettings>(() =>
    this.builtin() ? '/api/model/settings' : undefined,
  );
  private readonly choices = httpResource<ModelChoices>(() =>
    this.builtin() ? '/api/model/choices' : undefined,
  );

  /** The key, the settings and the choices are read: the block below the example shows at once, in its place. */
  protected readonly read = computed(
    () => !this.key.isLoading() && !this.settings.isLoading() && !this.choices.isLoading(),
  );

  /** The tier chosen here, or the one the server keeps. */
  private readonly tier = computed<Tier>(
    () => this.answers.tier() ?? this.storedSettings()?.tier ?? 'balanced',
  );
  /** A failed read keeps the tier names without prices and offers to read again. */
  protected readonly modelsFailed = computed(
    () => !!this.settings.error() || !!this.choices.error(),
  );
  private readonly storedSettings = computed(() =>
    this.settings.hasValue() ? this.settings.value() : undefined,
  );
  protected readonly tiers = computed(() => {
    const choices = this.choices.hasValue() ? this.choices.value() : undefined;
    const settings = this.storedSettings();
    return TIERS.map((tier) => {
      const choice = choices?.tiers.find((c) => c.tier === tier);
      const view = choices && choice && settings ? tierView(choices, choice, settings) : null;
      const estimate = view?.estimate ?? null;
      return {
        tier,
        chosen: this.tier() === tier,
        price: estimate === null ? '' : usd(estimate),
      };
    });
  });

  protected reloadModels(): void {
    if (this.settings.error()) this.settings.reload();
    if (this.choices.error()) this.choices.reload();
  }

  protected pickTier(tier: Tier): void {
    this.answers.change(this.answers.tier, tier);
  }

  protected async copy(): Promise<void> {
    const clipboard = globalThis.navigator?.clipboard;
    if (!clipboard) return;
    try {
      await clipboard.writeText(this.mcpJson.replace('\n  ', ' '));
      this.copied.set(true);
    } catch {
      this.copied.set(false);
    }
  }
}

/** Whether the key the server keeps passed its last check. */
export function keyWorks(key: ModelKey | undefined): boolean {
  return !!key?.set && key.checkOutcome === 'accepted';
}
