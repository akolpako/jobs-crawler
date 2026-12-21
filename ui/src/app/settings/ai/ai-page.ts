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
} from '@angular/core';
import { form, FormField, max, min, required, submit, validate } from '@angular/forms/signals';
import { JobsApi } from '../../api/jobs-api';
import { ModelChoices, ModelKey, ModelSettings, ModelTier } from '../../api/model';
import { problemMessage } from '../../api/problem';
import { I18n } from '../../i18n/i18n';
import { PipelineStore } from '../../pipeline/pipeline-store';
import { HasUnsavedChanges, unsavedChanges } from '../../routing/unsaved-changes';
import { AiDraft, draftChanges, rebaseDraft, toDraft, toSettings } from './ai-draft';
import { LoadProblem } from '../../shared/load-problem/load-problem';
import { SaveBar } from '../../shared/save-bar/save-bar';
import { SaveConflict } from '../../shared/save-conflict/save-conflict';
import { focusWhenRendered } from '../../shared/focus';
import { Tip } from '../../shared/tip/tip';
import { AiKeyCard } from './ai-key-card';
import {
  estimate,
  keyModels,
  RoleView,
  shortName,
  stepUp,
  TIERS,
  tierView,
  TierView,
  unknownModels,
} from './model-choice';

const EMPTY: AiDraft = {
  mode: 'auto',
  tier: 'balanced',
  small: '',
  large: '',
  briefs: true,
  translate: true,
  cvAdvice: true,
  vacancies: 100,
  cost: null,
};

/** A model of a manual list: its id, and whether it has no price. */
interface ListedModel {
  readonly id: string;
  readonly unpriced: boolean;
}

/**
 * Settings → AI: the provider, its key and how the server evaluates with it. By default the server picks both models
 * by a tier from its table and the models the key may use; Manual names them. The estimate of each choice follows
 * the switches of the form before Save.
 */
@Component({
  selector: 'app-ai-page',
  imports: [FormField, AiKeyCard, LoadProblem, SaveBar, SaveConflict, Tip],
  templateUrl: './ai-page.html',
  styleUrls: ['./ai-page.css', '../switch.css'],
})
export class AiPage implements HasUnsavedChanges {
  private readonly api = inject(JobsApi);
  /** The pipeline store is asked for only when the key or the settings change, as the shell has it already. */
  private readonly injector = inject(Injector);
  private readonly i18n = inject(I18n);
  private readonly heading = viewChild<ElementRef<HTMLElement>>('heading');
  private readonly note = viewChild<ElementRef<HTMLElement>>('note');
  protected readonly t = this.i18n.t;
  protected readonly w = computed(() => this.t().settings.ai);
  protected readonly tiers = TIERS;

  protected readonly settings = this.api.modelSettings();
  /** The spend of the last 30 days for the foot; the foot leaves it out while it is unread or failed. */
  protected readonly usage = this.api.modelUsage();
  protected readonly usageLine = computed(() => {
    if (!this.usage.hasValue()) return null;
    const usage = this.usage.value();
    const cost = usage.unpricedRuns > 0 ? '—' : this.money(usage.costUsd);
    return this.w().usage(cost, usage.runs);
  });
  protected readonly key = this.api.modelKey();
  /** Counts the changes of the key, each of which reads the choices anew. */
  private readonly keyRevision = signal(0);
  protected readonly choices = this.api.modelChoices(this.keyRevision);
  /** The last choices read: a new read after a change of the key keeps the page as it is until it answers. */
  protected readonly lastChoices = linkedSignal<ModelChoices | undefined, ModelChoices | undefined>(
    {
      source: () => (this.choices.hasValue() ? this.choices.value() : undefined),
      computation: (choices, previous) => choices ?? previous?.value,
    },
  );

  protected readonly loadError = computed(() => {
    const error = this.settings.error() ?? this.key.error() ?? this.choices.error();
    return error ? problemMessage(error, this.t().problem) : null;
  });
  protected readonly loaded = computed(
    () => this.settings.hasValue() && this.key.hasValue() && !!this.lastChoices(),
  );

  protected readonly draft = linkedSignal<AiDraft>(() =>
    this.settings.hasValue() ? toDraft(this.settings.value()) : EMPTY,
  );
  protected readonly aiForm = form(this.draft, (path) => {
    const manual = ({ valueOf }: { valueOf: (p: typeof path.mode) => string }) =>
      valueOf(path.mode) === 'manual';
    required(path.small, { when: manual });
    required(path.large, { when: manual });
    required(path.vacancies);
    min(path.vacancies, 1);
    max(path.vacancies, 1000);
    validate(path.vacancies, ({ value }) =>
      Number.isInteger(value()) ? null : { kind: 'wholeNumber' },
    );
    min(path.cost, 0);
    max(path.cost, 1000);
    validate(path.cost, ({ value }) => (Number.isNaN(value()) ? { kind: 'unread' } : null));
  });
  readonly unsavedChanges = unsavedChanges(() =>
    this.settings.hasValue() ? draftChanges(this.draft(), this.settings.value()) : 0,
  );
  protected readonly saving = signal(false);
  protected readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** The server's words of a save refused as stale; `null` once the stored version is read again. */
  protected readonly conflict = signal<string | null>(null);

  /** Whether the tiers show the models of a check of the key, not the first ones of their lists. */
  protected readonly checked = computed(() => (this.lastChoices()?.checkedAt ?? null) !== null);
  protected readonly rows = computed<readonly TierView[]>(() => {
    const choices = this.lastChoices();
    if (!choices) return [];
    const draft = this.draft();
    return choices.tiers.map((tier) => tierView(choices, tier, draft));
  });
  protected readonly noTableModel = computed(
    () => this.checked() && this.rows().every((row) => !row.small || !row.large),
  );
  protected readonly unknown = computed(() =>
    this.lastChoices()
      ? unknownModels(this.lastChoices()!)
          .map((model) => model.name)
          .join(', ')
      : '',
  );
  protected readonly listed = computed<readonly ListedModel[]>(() => {
    const choices = this.lastChoices();
    if (!choices) return [];
    return keyModels(choices).map((model) => ({
      id: model.id,
      unpriced: !model.priced,
    }));
  });
  /** The saved manual models the key may no longer use, which their list keeps so the form shows them. */
  protected readonly missing = computed(() => {
    const draft = this.draft();
    if (!this.checked() || draft.mode !== 'manual') return [];
    const ids = new Set(this.listed().map((model) => model.id));
    return [...new Set([draft.small, draft.large])].filter((id) => id && !ids.has(id));
  });
  protected readonly manualEstimate = computed(() => {
    const draft = this.draft();
    const choices = this.lastChoices();
    if (!choices) return null;
    return estimate(choices, draft.small.trim(), draft.large.trim(), draft);
  });
  /** The two models of the chosen tier or of Manual; `null` while the tier has none. */
  private readonly chosen = computed(() => {
    const draft = this.draft();
    if (draft.mode === 'manual') return { small: draft.small.trim(), large: draft.large.trim() };
    const row = this.rows().find((candidate) => candidate.tier === draft.tier);
    return row?.small && row.large ? { small: row.small.id, large: row.large.id } : null;
  });
  /** Per 100 new vacancies of a run after the first, with the chosen models. */
  protected readonly laterEstimate = computed(() => this.chosenEstimate('laterBriefs'));
  /**
   * The money limit a first run of the chosen pair would reach before the vacancy limit of a step; `null` without a
   * limit or with one it stays under.
   */
  protected readonly exceededLimit = computed(() => {
    const { cost, vacancies } = this.draft();
    const per100 = this.chosenEstimate('briefs');
    if (per100 === null || cost === null) return null;
    return cost > 0 && (per100 * vacancies) / 100 > cost ? cost : null;
  });
  protected readonly keyModelCount = computed(() => this.listed().length);

  /**
   * The model that writes the CV advice with the unsaved choices, as the server picks it: the large one of the tier
   * above, or the large one of Manual; `null` with the advice off or with no such model.
   */
  protected readonly adviceModel = computed((): string | null => {
    const choices = this.lastChoices();
    const draft = this.draft();
    if (!choices || !draft.cvAdvice) return null;
    if (draft.mode === 'auto') {
      return this.rows().find((row) => row.tier === draft.tier)?.prepare?.name ?? null;
    }
    const large = draft.large.trim();
    const offered = !this.checked() || this.listed().some((model) => model.id === large);
    return large && offered ? shortName(choices, large) : null;
  });
  /** What the switch of CV advice sends, and why its model can be stronger than those of the tier. */
  protected readonly adviceTip = computed(() => {
    const w = this.w();
    const draft = this.draft();
    const above = draft.mode === 'auto' && stepUp(draft.tier) !== draft.tier;
    return above ? `${w.cvAdviceWhy} ${w.cvAdviceAbove}` : w.cvAdviceWhy;
  });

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
    if (deletes && Number.isNaN(this.draft().cost)) this.setCost(null);
  }

  private setCost(cost: number | null): void {
    this.draft.update((draft) => ({ ...draft, cost }));
  }

  private chosenEstimate(run: 'briefs' | 'laterBriefs'): number | null {
    const choices = this.lastChoices();
    const pair = this.chosen();
    return choices && pair ? estimate(choices, pair.small, pair.large, this.draft(), run) : null;
  }

  protected money(value: number): string {
    return `$${value.toFixed(2)}`;
  }

  /** The models a tier gives now: one name when both steps use the same. */
  protected modelNames(row: TierView): string {
    const small = row.small?.name ?? '';
    const large = row.large?.name ?? '';
    return small === large ? small : `${small} · ${large}`;
  }

  /** What a tier does and the model of each step, expected until the key is checked. */
  protected tierTip(row: TierView): string {
    const w = this.w();
    const what = w.tierWhat[row.tier];
    if (!row.small || !row.large) return what;
    const models =
      `${w.roles.filter} ${row.small.id} · ${w.roles.rating} ${row.large.id} · ` +
      `${w.roles.prepare} ${row.prepare?.id ?? w.noModel}`;
    return `${what} ${models}${this.checked() ? '' : ` · ${w.expected}`}`;
  }

  /** Back to the saved settings; after a refused save those are read again. */
  protected discard(): void {
    if (!this.settings.hasValue()) return;
    this.draft.set(toDraft(this.settings.value()));
    this.aiForm().reset();
    this.message.set(null);
    if (this.conflict() !== null) {
      this.conflict.set(null);
      this.settings.reload();
    }
    focusWhenRendered(this.injector, () => this.heading()?.nativeElement ?? null);
  }

  /** Reads the stored settings and puts the user's unsaved choices back on top. */
  protected async reloadKeeping(): Promise<void> {
    if (!this.settings.hasValue()) return;
    let stored: ModelSettings;
    try {
      stored = await this.api.readModelSettings();
    } catch (error) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    const draft = rebaseDraft(this.settings.value(), this.draft(), stored);
    this.settings.value.set(stored);
    this.draft.set(draft);
    this.conflict.set(null);
    const words = this.t().settings;
    this.say('ok', this.unsavedChanges() > 0 ? words.rebased : words.alreadyStored);
  }

  private say(kind: 'ok' | 'error', text: string): void {
    this.message.set({ kind, text });
    focusWhenRendered(this.injector, () => this.note()?.nativeElement ?? null);
  }

  /** The models of a row that stand in for others, each once: Prepare often stands in where the rating does. */
  protected substitutes(row: TierView): readonly RoleView[] {
    const roles = [row.small, row.large, row.prepare].filter(
      (role): role is RoleView => !!role?.instead,
    );
    return roles.filter(
      (role, index) => roles.findIndex((other) => other.instead === role.instead) === index,
    );
  }

  /** Manual starts from the models of the tier chosen before it; a tier keeps the models of Manual out of a save. */
  protected pickTier(tier: ModelTier): void {
    this.draft.update((draft) => ({ ...draft, mode: 'auto', tier }));
  }

  protected pickManual(): void {
    const draft = this.draft();
    if (draft.mode === 'manual') return;
    const row = this.rows().find((candidate) => candidate.tier === draft.tier);
    this.draft.set({
      ...draft,
      mode: 'manual',
      small: row?.small?.id ?? draft.small,
      large: row?.large?.id ?? draft.large,
    });
  }

  /** The play button of the strip follows the key at once, not at the next read of the pipeline. */
  protected keyChanged(key: ModelKey): void {
    this.key.value.set(key);
    this.keyRevision.update((revision) => revision + 1);
    this.injector.get(PipelineStore).reload();
  }

  protected retry(): void {
    this.settings.reload();
    this.key.reload();
    this.choices.reload();
    this.usage.reload();
  }

  protected save(event?: Event): void {
    event?.preventDefault();
    if (!this.settings.hasValue()) return;
    const saved = this.settings.value();
    submit(this.aiForm, async () => {
      this.message.set(null);
      this.conflict.set(null);
      this.saving.set(true);
      try {
        this.settings.value.set(await this.api.saveModelSettings(toSettings(this.draft(), saved)));
        this.aiForm().reset();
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
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.conflict.set(problemMessage(error, this.t().problem));
      return;
    }
    this.say('error', problemMessage(error, this.t().problem));
  }

  protected i18nDate(day: string): string {
    return this.i18n.formats().date(day);
  }
}
