import { ChoosableModel, ModelChoices, ModelTier, StepCosts, TierChoice } from '../../api/model';

/** What the estimate counts besides the filter and the rating: the switches of the form, saved or not. */
export interface EstimateSwitches {
  readonly briefs: boolean;
  readonly translate: boolean;
}

/** A model of a tier as its row shows it. */
export interface RoleView {
  readonly id: string;
  /** The name without "Claude", such as `Sonnet 5.5`. */
  readonly name: string;
  /** The name of the first model of the tier's list when the key may not use it; `null` when this is that model. */
  readonly instead: string | null;
  /** Whether the stand-in costs more on its steps than the model it stands in for. */
  readonly dearer: boolean;
}

/** One tier as its row shows it; `small` and `large` are `null` when no model of its list is available. */
export interface TierView {
  readonly tier: ModelTier;
  readonly small: RoleView | null;
  readonly large: RoleView | null;
  /** The model of Prepare: the large one of the tier above, as the server takes it; `null` when it has none. */
  readonly prepare: RoleView | null;
  /** Per 100 new vacancies in dollars; `null` without both models or without a price. */
  readonly estimate: number | null;
}

export const TIERS: readonly ModelTier[] = ['economy', 'balanced', 'quality'];

/** The tier whose large model does Prepare: one above, `quality` staying itself, as on the server. */
export function stepUp(tier: ModelTier): ModelTier {
  switch (tier) {
    case 'economy':
      return 'balanced';
    case 'balanced':
    case 'quality':
      return 'quality';
  }
}

export function findModel(choices: ModelChoices, id: string): ChoosableModel | undefined {
  return choices.models.find((model) => model.id === id);
}

/** The name of a model without the name of the family: `Sonnet 5.5`; the id itself for a model nobody named. */
export function shortName(choices: ModelChoices, id: string): string {
  const name = findModel(choices, id)?.name ?? id;
  return name.replace(/^Claude\s+/, '');
}

/**
 * The cost of 100 new vacancies on a pair: the filter and the translation on the small model, the rating and the
 * briefs on the large one, the briefs and the translation only while their switches are on. A first run writes a
 * brief for every company it rates (`briefs`), a later one only for new companies (`laterBriefs`). `null` when
 * either model has no price.
 */
export function estimate(
  choices: ModelChoices,
  small: string,
  large: string,
  switches: EstimateSwitches,
  run: 'briefs' | 'laterBriefs' = 'briefs',
): number | null {
  const smallCost = findModel(choices, small)?.cost;
  const largeCost = findModel(choices, large)?.cost;
  if (!smallCost || !largeCost) return null;
  return (
    smallCost.filter +
    largeCost.rating +
    (switches.briefs ? largeCost[run] : 0) +
    (switches.translate ? smallCost.translation : 0)
  );
}

function smallSteps(cost: StepCosts): number {
  return cost.filter + cost.translation;
}

function largeSteps(cost: StepCosts): number {
  return cost.rating + cost.briefs;
}

function role(
  choices: ModelChoices,
  id: string | null,
  preferred: string | null | undefined,
  steps: (cost: StepCosts) => number,
): RoleView | null {
  if (!id) return null;
  if (!preferred || preferred === id) {
    return { id, name: shortName(choices, id), instead: null, dearer: false };
  }
  const own = findModel(choices, id)?.cost;
  const first = findModel(choices, preferred)?.cost;
  return {
    id,
    name: shortName(choices, id),
    instead: shortName(choices, preferred),
    dearer: !!own && !!first && steps(own) > steps(first),
  };
}

export function tierView(
  choices: ModelChoices,
  tier: TierChoice,
  switches: EstimateSwitches,
): TierView {
  const small = role(choices, tier.small, tier.smallPreferred, smallSteps);
  const large = role(choices, tier.large, tier.largePreferred, largeSteps);
  const above = choices.tiers.find((candidate) => candidate.tier === stepUp(tier.tier));
  const prepare = above ? role(choices, above.large, above.largePreferred, largeSteps) : null;
  return {
    tier: tier.tier,
    small,
    large,
    prepare,
    estimate: small && large ? estimate(choices, small.id, large.id, switches) : null,
  };
}

/** The models the provider gives the key at its last check; empty before a check. */
export function keyModels(choices: ModelChoices): readonly ChoosableModel[] {
  return choices.models.filter((model) => model.available === true);
}

/** The models the provider gives the key that the server's table does not know. */
export function unknownModels(choices: ModelChoices): readonly ChoosableModel[] {
  return keyModels(choices).filter((model) => !model.known);
}
