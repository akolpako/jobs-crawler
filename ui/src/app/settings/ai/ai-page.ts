import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  linkedSignal,
  signal,
  viewChild,
  viewChildren,
  afterRenderEffect,
  DOCUMENT,
} from '@angular/core';
import { form, FormField, max, min, required, submit, validate } from '@angular/forms/signals';
import { JobsApi } from '../../api/jobs-api';
import {
  AiStage,
  AiTask,
  ModelOptions,
  ModelPlan,
  ModelTier,
  ProviderKind,
  ProviderOption,
  StageWorker,
} from '../../api/model';
import { problemMessage, problemProperty } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { PipelineStore } from '../../pipeline/pipeline-store';
import { HasUnsavedChanges, unsavedChanges } from '../../routing/unsaved-changes';
import { focusWhenRendered } from '../../shared/focus';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { SaveBar } from '../../shared/save-bar/save-bar';
import { SaveConflict } from '../../shared/save-conflict/save-conflict';
import { StagePicture } from '../../shared/stage-picture/stage-picture';
import { Tip } from '../../shared/tip/tip';
import {
  Choice,
  filled,
  isEmpty,
  LimitsDraft,
  planChanges,
  PlanDraft,
  presetOf,
  PRESET_PROVIDER,
  providerOf,
  rebaseDraft,
  rebaseLimits,
  released,
  toDraft,
  toLimits,
  toPlan,
  usersOf,
  withChoice,
} from './plan-draft';
import { ProviderDialog } from './provider-dialog';
import { ProviderList } from './provider-list';
import { SkillDialog } from './skill-dialog';
import { StageWorkerSwitch } from './stage-worker';
import {
  chosenModel,
  fixedChoice,
  isReady,
  lacksWebSearch,
  money,
  providerIn,
  totalCost,
} from './task-models';
import { TaskRow } from './task-row';

/** The dialog on the page: of a provider, for the task whose list asked for it or for none, or of the skill. */
type Dialog =
  | { readonly kind: 'provider'; readonly provider: ProviderKind; readonly task: AiTask | null }
  | { readonly kind: 'skill' };

const NOTHING: PlanDraft = toDraft({
  evaluate: 'api',
  prepare: 'api',
  limits: { costUsd: 0, vacanciesPerStage: 100 },
  tasks: [],
  version: null,
});
const TIERS: readonly ModelTier[] = ['economy', 'balanced', 'quality'];
const STAGES: readonly AiStage[] = ['collect', 'evaluate', 'prepare'];

/**
 * Settings → AI: who can do the work of the AI, and which model does each task of a stage. A key is stored by its
 * dialog at once; everything else is a draft until Save.
 */
@Component({
  selector: 'app-ai-page',
  imports: [
    FormField,
    LoadProblem,
    ProviderDialog,
    ProviderList,
    SaveBar,
    SaveConflict,
    SkillDialog,
    StagePicture,
    StageWorkerSwitch,
    TaskRow,
    Tip,
  ],
  templateUrl: './ai-page.html',
  styleUrls: ['./ai-page.css', './seg.css'],
})
export class AiPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  /** The pipeline store is asked for only when a key or the plan changes, as the shell has it already. */
  private readonly injector = inject(Injector);
  private readonly document = inject(DOCUMENT);
  private readonly i18n = inject(I18n);
  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly note = viewChild<ElementRef<HTMLElement>>('note');
  private readonly taskRows = viewChildren(TaskRow);
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.ai);
  protected readonly p = computed(() => this.t().settings.aiPlan);
  protected readonly tiers = TIERS;

  protected readonly options = this.api.modelOptions();
  protected readonly plan = this.api.modelPlan();
  /** The link of the card check and the spend of the foot are left out while they are unread or failed. */
  private readonly sources = this.api.sources();
  private readonly usage = this.api.modelUsage();

  protected readonly loadError = computed(() => {
    const error = this.options.error() ?? this.plan.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly loaded = computed(() => this.options.hasValue() && this.plan.hasValue());

  protected readonly draft = linkedSignal<PlanDraft>(() =>
    this.plan.hasValue() ? toDraft(this.plan.value()) : NOTHING,
  );
  protected readonly stored = computed(() =>
    this.plan.hasValue() ? toDraft(this.plan.value()) : NOTHING,
  );
  protected readonly limits = linkedSignal<LimitsDraft>(() =>
    this.plan.hasValue() ? toLimits(this.plan.value()) : { vacancies: 100, cost: null },
  );
  protected readonly limitsForm = form(this.limits, (path) => {
    required(path.vacancies);
    min(path.vacancies, 1);
    max(path.vacancies, 1000);
    validate(path.vacancies, ({ value }) =>
      Number.isInteger(value()) ? null : { kind: 'wholeNumber' },
    );
    min(path.cost, 0);
    max(path.cost, 1000);
    validate(path.cost, ({ value }) => {
      const cost = value();
      if (cost === null) return null;
      if (Number.isNaN(cost)) return { kind: 'unread' };
      return Math.round(cost * 100) / 100 === cost ? null : { kind: 'cents' };
    });
  });
  readonly unsavedChanges = unsavedChanges(() =>
    this.plan.hasValue() ? planChanges(this.plan.value(), this.draft(), this.limits()) : 0,
  );

  protected readonly dialog = signal<Dialog | null>(null);
  protected readonly saving = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** What became of a key, said by the providers. */
  protected readonly keyNote = signal<string | null>(null);
  /** The server's words of a save refused as stale; `null` once the stored version is read again. */
  protected readonly conflict = signal<string | null>(null);
  /** The task whose choice the server did not take, and why. */
  protected readonly refusal = signal<{ task: AiTask; text: string } | null>(null);

  protected readonly lastUsed = computed(() => {
    const at = this.options.hasValue() ? this.options.value().agent.lastCallAt : null;
    return at ? this.i18n.formats().moment(at, new Date()) : null;
  });
  protected readonly preset = computed(() => presetOf(this.draft()));
  protected readonly storedPreset = computed(() => presetOf(this.stored()));
  protected readonly stages = computed(() => {
    const options = this.options.hasValue() ? this.options.value().tasks : [];
    return STAGES.map((stage) => ({
      stage,
      worker: stage === 'collect' ? null : { stage, by: this.draft()[stage] },
      agent: stage !== 'collect' && this.draft()[stage] === 'agent',
      changed: stage !== 'collect' && this.draft()[stage] !== this.stored()[stage],
      tasks: options.filter((task) => task.stage === stage),
    }));
  });
  /** A preset fills from Anthropic's models: it is not offered to who set up another provider only. */
  protected readonly presetsOffered = computed(() => {
    if (!this.options.hasValue()) return false;
    const options = this.options.value();
    const provider = providerIn(options, PRESET_PROVIDER);
    return (!!provider && isReady(provider)) || !options.providers.some(isReady);
  });
  /** Without presets, the line that says what to do instead, for as long as a task of the app has no model. */
  protected readonly chooseEach = computed(() => {
    if (!this.options.hasValue() || this.presetsOffered()) return null;
    const options = this.options.value();
    const waits = this.stages().some(
      (row) =>
        !row.agent &&
        row.tasks.some(({ task }) => {
          const choice = this.draft().choices[task];
          const provider = providerIn(options, providerOf(choice));
          return choice.kind !== 'off' && !(provider && isReady(provider));
        }),
    );
    return waits ? this.p().chooseEach(providerIn(options, PRESET_PROVIDER)?.name ?? '') : null;
  });
  /** Why tasks wait for a model: the key opens none that a preset names. `null` when that is not the case. */
  protected readonly noModels = computed(() => {
    if (!this.options.hasValue()) return null;
    const options = this.options.value();
    const provider = providerIn(options, PRESET_PROVIDER);
    if (!provider || !isReady(provider) || provider.modelsAsOf === null) return null;
    if (options.presets.some((preset) => preset.tasks.length > 0)) return null;
    const waits = this.stages().some(
      (row) =>
        !row.agent &&
        row.tasks.some(({ task }) => {
          const choice = this.draft().choices[task];
          return choice.kind !== 'off' && !chosenModel(options, task, choice);
        }),
    );
    return waits ? this.p().noModels(provider.name) : null;
  });
  /** Whether the dialog of a key was last opened by the button of that notice. */
  private fromNotice = false;
  /** The notice takes its button with it once the key opens the models: the focus goes to the heading then. */
  private readonly keepFocus = afterRenderEffect(() => {
    if (this.dialog() !== null || this.noModels() !== null || !this.fromNotice) return;
    this.fromNotice = false;
    if (this.document.activeElement === this.document.body) this.heading()?.nativeElement.focus();
  });
  protected readonly cardCheckSources = computed(() => {
    if (!this.sources.hasValue()) return null;
    const enabled = this.sources.value().filter((source) => source.enabled);
    const on = enabled.filter((source) => source.cardCheck);
    return enabled.length > 0 ? this.p().sources(on.length, enabled.length) : null;
  });
  protected readonly total = computed(() => {
    if (!this.options.hasValue()) return null;
    const options = this.options.value();
    const total = totalCost(options, this.draft());
    if (!total) return null;
    const p = this.p();
    return {
      cost: total.usd > 0 ? p.about(money(total.usd)) : null,
      per: p.total(options.estimate.vacancies),
      unknown: total.unknown > 0 ? p.withoutPrice(total.unknown) : null,
      tip: p.totalTip(this.i18n.formats().date(options.pricesAsOf)),
    };
  });
  protected readonly usageLine = computed(() => {
    if (!this.usage.hasValue()) return null;
    const { unpricedRuns, costUsd, runs } = this.usage.value();
    return this.w().usage(unpricedRuns > 0 ? '—' : `$${costUsd.toFixed(2)}`, runs);
  });
  protected readonly dialogProvider = computed(() => {
    const dialog = this.dialog();
    if (dialog?.kind !== 'provider' || !this.options.hasValue()) return null;
    return providerIn(this.options.value(), dialog.provider) ?? null;
  });
  protected readonly dialogUsers = computed(() => {
    const provider = this.dialogProvider()?.provider;
    if (!provider) return [];
    const drafted = usersOf(provider, this.draft());
    const stored = usersOf(provider, this.stored());
    return this.options.hasValue()
      ? this.options
          .value()
          .tasks.map((task) => task.task)
          .filter((task) => drafted.includes(task) || stored.includes(task))
      : [];
  });

  protected openProvider(provider: ProviderKind, task: AiTask | null = null): void {
    this.keyNote.set(null);
    this.fromNotice = false;
    this.dialog.set({ kind: 'provider', provider, task });
  }

  /** The fix of a key that opens no model of the presets. */
  protected changeKey(): void {
    this.openProvider(PRESET_PROVIDER);
    this.fromNotice = true;
  }

  protected openRow(row: ProviderKind | 'skill'): void {
    if (row === 'skill') this.dialog.set({ kind: 'skill' });
    else this.openProvider(row);
  }

  /** The presets are of one provider, which has to be set up first. */
  protected fill(tier: ModelTier): void {
    if (!this.options.hasValue()) return;
    const provider = providerIn(this.options.value(), PRESET_PROVIDER);
    if (!provider || !isReady(provider)) {
      this.openProvider(PRESET_PROVIDER);
      return;
    }
    this.refusal.set(null);
    this.draft.update((draft) => filled(draft, tier));
  }

  protected choose(task: AiTask, choice: Choice): void {
    if (this.refusal()?.task === task) this.refusal.set(null);
    this.draft.update((draft) => withChoice(draft, task, choice));
  }

  protected leaveTo(stage: 'evaluate' | 'prepare', worker: StageWorker): void {
    this.draft.update((draft) => ({ ...draft, [stage]: worker }));
    if (worker === 'agent' && !this.lastUsed()) this.dialog.set({ kind: 'skill' });
  }

  /**
   * A first key fills the one task it was entered for, or an empty page with Balanced when the presets are of its
   * provider; Save decides.
   */
  protected async keyStored(provider: ProviderOption): Promise<void> {
    const dialog = this.dialog();
    const task = dialog?.kind === 'provider' ? dialog.task : null;
    this.dialog.set(null);
    await this.readAgain(provider);
    if (task) this.chooseFirst(task, provider.provider);
    else if (provider.provider === PRESET_PROVIDER && isEmpty(this.draft()))
      this.draft.update((draft) => filled(draft, 'balanced'));
    const words = this.p().dialog;
    this.keyNote.set(
      provider.state === 'accepted'
        ? words.saved(provider.name, provider.models.length)
        : words.savedUnchecked(provider.name),
    );
  }

  protected async keyDeleted(): Promise<void> {
    const provider = this.dialogProvider();
    this.dialog.set(null);
    if (!provider || !this.options.hasValue()) return;
    const mayBeOff = new Set(
      this.options
        .value()
        .tasks.filter((task) => task.mayBeOff)
        .map((task) => task.task),
    );
    this.draft.update((draft) => released(draft, provider.provider, (task) => mayBeOff.has(task)));
    await this.readAgain({ ...provider, state: 'missing', hint: null, models: [] });
    this.keyNote.set(this.p().dialog.deleted(provider.name));
  }

  /**
   * A key changes the models, the presets and the version of the plan, so both are read again under the unsaved
   * choices. When that fails the page goes on with the provider as its dialog left it: a stale plan is refused by
   * the save, which offers to read it again.
   */
  protected async readAgain(provider: ProviderOption | null): Promise<void> {
    this.injector.get(PipelineStore).reload();
    try {
      const [options, plan] = await Promise.all([
        this.api.readModelOptions(),
        this.api.readModelPlan(),
      ]);
      this.options.value.set(options);
      this.rebase(plan);
    } catch {
      if (!provider || !this.options.hasValue()) return;
      this.options.value.set(withProvider(this.options.value(), provider));
    }
  }

  /**
   * A number field drops letters before they reach it (Chromium, WebKit): a pasted `abc` leaves it empty and without
   * `badInput`, which the form would take for a limit taken away. So an insert that empties it is kept as unread.
   * Heard on the box around the field, after the form has read the field.
   */
  protected costInserted(event: Event): void {
    const field = event.target as HTMLInputElement;
    const inserted = (event as InputEvent).inputType?.startsWith('insert');
    if (inserted && field.value === '' && !field.validity.badInput) this.setCost(Number.NaN);
  }

  /** A field emptied that way has nothing to delete, so a delete key fires no input: it means no limit. */
  protected costKey(event: KeyboardEvent): void {
    const deletes = event.key === 'Backspace' || event.key === 'Delete';
    if (deletes && Number.isNaN(this.limits().cost)) this.setCost(null);
  }

  /** Back to the saved plan; after a refused save it is read again. */
  protected discard(): void {
    if (!this.plan.hasValue()) return;
    this.draft.set(toDraft(this.plan.value()));
    this.limits.set(toLimits(this.plan.value()));
    this.limitsForm().reset();
    this.message.set(null);
    this.refusal.set(null);
    if (this.conflict() !== null) {
      this.conflict.set(null);
      this.plan.reload();
    }
    focusWhenRendered(this.injector, () => this.heading()?.nativeElement ?? null);
  }

  /** Reads the stored plan and puts the user's unsaved choices back on top. */
  protected async reloadKeeping(): Promise<void> {
    if (!this.plan.hasValue()) return;
    try {
      this.rebase(await this.api.readModelPlan());
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    this.conflict.set(null);
    const words = this.t().settings;
    this.say('ok', this.unsavedChanges() > 0 ? words.rebased : words.alreadyStored);
  }

  protected retry(): void {
    this.options.reload();
    this.plan.reload();
    this.sources.reload();
    this.usage.reload();
  }

  protected save(event?: Event): void {
    event?.preventDefault();
    if (!this.plan.hasValue()) return;
    const { version } = this.plan.value();
    submit(this.limitsForm, async () => {
      this.message.set(null);
      this.conflict.set(null);
      this.refusal.set(null);
      this.saving.set(true);
      try {
        const sent = toPlan(this.draft(), this.limits(), version);
        this.rebase(await this.api.saveModelPlan(sent), sent);
        this.limitsForm().reset();
        this.injector.get(PipelineStore).reload();
        this.say('ok', this.w().saved);
      } catch (error) {
        this.refused(error);
      } finally {
        this.saving.set(false);
      }
    });
  }

  private refused(error: unknown): void {
    const text = problemMessage(error, this.t().problem);
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.conflict.set(text);
      return;
    }
    const named = problemProperty(error, 'task');
    const row = this.taskRows().find((each) => each.task().task === named && !each.agent());
    if (!row) {
      this.say('error', text);
      return;
    }
    this.refusal.set({ task: row.task().task, text });
    row.focusPicker();
  }

  /** Takes the stored plan and keeps what the user changed since `was`, also while a save was under way. */
  private rebase(stored: ModelPlan, was = this.plan.value()): void {
    if (!was) return;
    const draft = rebaseDraft(was, this.draft(), stored);
    const limits = rebaseLimits(was, this.limits(), stored);
    this.plan.value.set(stored);
    this.draft.set(draft);
    this.limits.set(limits);
  }

  private chooseFirst(name: AiTask, kind: ProviderKind): void {
    if (!this.options.hasValue()) return;
    const provider = providerIn(this.options.value(), kind);
    const task = this.options.value().tasks.find((each) => each.task === name);
    if (!provider || !task) return;
    const model = provider.models.find((each) => !lacksWebSearch(task, provider, each));
    if (model) this.choose(name, fixedChoice(kind, model, null));
  }

  private setCost(cost: number | null): void {
    this.limits.update((limits) => ({ ...limits, cost }));
  }

  private say(kind: 'ok' | 'error', text: string): void {
    this.message.set({ kind, text });
    focusWhenRendered(this.injector, () => this.note()?.nativeElement ?? null);
  }
}

function withProvider(options: ModelOptions, provider: ProviderOption): ModelOptions {
  return {
    ...options,
    providers: options.providers.map((each) =>
      each.provider === provider.provider ? provider : each,
    ),
  };
}
