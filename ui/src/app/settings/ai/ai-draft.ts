import { ModelSettings, ModelTier } from '../../api/model';
import { mineOr } from '../rebase';

/** The form of the models, switches and limits; the models of Manual stay in it while a tier is chosen. */
export interface AiDraft {
  readonly mode: 'auto' | 'manual';
  /** The tier chosen in the form; `balanced` when the form opened under Manual. */
  readonly tier: ModelTier;
  readonly small: string;
  readonly large: string;
  readonly briefs: boolean;
  readonly translate: boolean;
  readonly cvAdvice: boolean;
  readonly vacancies: number;
  /**
   * The money limit of a run in dollars; `null` for an empty field, which is no limit, `NaN` for text the field could
   * not read, which the form refuses.
   */
  readonly cost: number | null;
}

export function toDraft(settings: ModelSettings): AiDraft {
  return {
    mode: settings.mode,
    tier: settings.tier ?? 'balanced',
    small: settings.smallModel ?? '',
    large: settings.largeModel ?? '',
    briefs: settings.briefs,
    translate: settings.translate,
    cvAdvice: settings.cvAdvice,
    vacancies: settings.limits.vacanciesPerStage,
    cost: settings.limits.costUsd || null,
  };
}

/** The settings as a save sends them: a tier without models, or Manual with two models and no tier. */
export function toSettings(draft: AiDraft, saved: ModelSettings): ModelSettings {
  const manual = draft.mode === 'manual';
  return {
    ...saved,
    mode: draft.mode,
    tier: manual ? null : draft.tier,
    smallModel: manual ? draft.small.trim() : null,
    largeModel: manual ? draft.large.trim() : null,
    briefs: draft.briefs,
    translate: draft.translate,
    cvAdvice: draft.cvAdvice,
    limits: { vacanciesPerStage: draft.vacancies, costUsd: draft.cost ?? 0 },
  };
}

/**
 * `mine`, typed against `was`, put on top of `now`. The mode, the tier and the two models are one choice, kept or
 * taken together.
 */
export function rebaseDraft(was: ModelSettings, mine: AiDraft, now: ModelSettings): AiDraft {
  const before = toDraft(was);
  const stored = toDraft(now);
  const sent = toSettings(mine, was);
  const chosen = (['mode', 'tier', 'smallModel', 'largeModel'] as const).some(
    (field) => sent[field] !== was[field],
  );
  const { mode, tier, small, large } = chosen ? mine : stored;
  return {
    mode,
    tier,
    small,
    large,
    briefs: mineOr(before.briefs, mine.briefs, stored.briefs),
    translate: mineOr(before.translate, mine.translate, stored.translate),
    cvAdvice: mineOr(before.cvAdvice, mine.cvAdvice, stored.cvAdvice),
    vacancies: mineOr(before.vacancies, mine.vacancies, stored.vacancies),
    cost: mineOr(before.cost, mine.cost, stored.cost),
  };
}

/** How many fields a save would change. */
export function draftChanges(draft: AiDraft, saved: ModelSettings): number {
  const next = toSettings(draft, saved);
  return [
    next.mode !== saved.mode,
    next.tier !== saved.tier,
    next.smallModel !== saved.smallModel,
    next.largeModel !== saved.largeModel,
    next.briefs !== saved.briefs,
    next.translate !== saved.translate,
    next.cvAdvice !== saved.cvAdvice,
    next.limits.vacanciesPerStage !== saved.limits.vacanciesPerStage,
    next.limits.costUsd !== saved.limits.costUsd,
  ].filter(Boolean).length;
}
