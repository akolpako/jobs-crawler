import { ModelPlan } from '../api/model';
import { TASKS, toDraft } from '../settings/ai/plan-draft';
import {
  BALANCED,
  EMPTY,
  fixedTask,
  NO_PROVIDER_KEY,
  offChoice,
  OPTIONS,
  presetChoice,
  withProvider,
  withTasks,
} from '../settings/ai/plan-testing';
import {
  adviceOn,
  AiAnswers,
  canEvaluate,
  cvRecipient,
  markedTier,
  onboardingPlan,
  stagesOf,
  usedTier,
} from './onboarding-ai';

type Stage = ModelPlan['evaluate'];
const NO_KEY = withProvider(NO_PROVIDER_KEY);
const BUILTIN: AiAnswers = { chosenMode: 'builtin', tier: null, cv: 'file', cvAdvice: null };
const CHOSEN: ModelPlan = withTasks(
  BALANCED,
  fixedTask('rating', 'claude-opus-5-5'),
  offChoice('translation'),
);

function choicesOf(plan: ModelPlan) {
  return toDraft(plan).choices;
}

describe('who does Evaluate and Prepare', () => {
  const stored = (evaluate: Stage, prepare: Stage): ModelPlan => ({
    ...BALANCED,
    evaluate,
    prepare,
  });

  it.each<[Stage, Stage]>([
    ['api', 'api'],
    ['agent', 'agent'],
    ['api', 'agent'],
    ['agent', 'api'],
  ])('keeps Evaluate %s and Prepare %s while page 8 is untouched', (evaluate, prepare) => {
    expect(stagesOf(null, stored(evaluate, prepare))).toEqual({ evaluate, prepare });
    expect(
      onboardingPlan(OPTIONS, stored(evaluate, prepare), { ...BUILTIN, chosenMode: null }),
    ).toMatchObject({ evaluate, prepare });
  });

  it('is the choice of page 8 once it was touched', () => {
    expect(stagesOf('agent', stored('api', 'agent'))).toEqual({
      evaluate: 'agent',
      prepare: 'agent',
    });
    expect(stagesOf('builtin', null)).toEqual({ evaluate: 'api', prepare: 'api' });
  });

  it('is the agent on a new installation, and unknown before the plan was read', () => {
    expect(stagesOf(null, EMPTY)).toEqual({ evaluate: 'agent', prepare: 'agent' });
    expect(stagesOf(null, null)).toBeNull();
  });
});

describe('the plan Onboarding stores', () => {
  describe('with the agent', () => {
    it('leaves Evaluate and Prepare to /jobs and keeps the choices', () => {
      const draft = onboardingPlan(OPTIONS, CHOSEN, {
        ...BUILTIN,
        chosenMode: 'agent',
        tier: 'quality',
      });

      expect(draft).toEqual({ ...toDraft(CHOSEN), evaluate: 'agent', prepare: 'agent' });
    });
  });

  describe('built-in with a key', () => {
    it('puts every task on Balanced when no preset was touched', () => {
      const draft = onboardingPlan(OPTIONS, EMPTY, BUILTIN);

      expect(draft).toEqual(
        toDraft(withTasks(EMPTY, ...TASKS.map((task) => presetChoice(task, 'balanced')))),
      );
    });

    it('puts every task on the chosen preset', () => {
      const draft = onboardingPlan(OPTIONS, EMPTY, { ...BUILTIN, tier: 'economy' });

      expect(usedTier(draft)).toBe('economy');
    });

    it('takes Evaluate and Prepare back from /jobs', () => {
      const stored: ModelPlan = { ...BALANCED, evaluate: 'agent', prepare: 'agent' };

      expect(onboardingPlan(OPTIONS, stored, BUILTIN)).toEqual(toDraft(BALANCED));
    });

    it('turns both CV tasks off without the CV advice', () => {
      const draft = onboardingPlan(OPTIONS, EMPTY, { ...BUILTIN, cvAdvice: false });

      expect([draft.choices.cv_review, draft.choices.cv_fit]).toEqual([
        { kind: 'off' },
        { kind: 'off' },
      ]);
      expect(draft.choices.rating).toEqual({ kind: 'preset', tier: 'balanced' });
    });

    it('keeps the advice on where no CV was chosen, whatever its switch said', () => {
      const answers: AiAnswers = { ...BUILTIN, cv: 'none', cvAdvice: false };

      expect(onboardingPlan(OPTIONS, EMPTY, answers).choices.cv_review).toEqual({
        kind: 'preset',
        tier: 'balanced',
      });
    });
  });

  describe('built-in without a key', () => {
    it('stores no preset, so the first key proposes one', () => {
      const draft = onboardingPlan(NO_KEY, EMPTY, { ...BUILTIN, tier: 'quality' });

      expect(draft).toEqual(toDraft(EMPTY));
      expect(canEvaluate(NO_KEY, draft)).toBe(false);
    });
  });

  describe('on an installation with AI settings', () => {
    it('keeps the choice of each task when its pages were not touched', () => {
      expect(onboardingPlan(OPTIONS, CHOSEN, BUILTIN).choices).toEqual(choicesOf(CHOSEN));
    });

    it('gives a model to a required task that has none', () => {
      const stored = withTasks(CHOSEN, {
        ...offChoice('hard_rules'),
        choice: 'unset',
      });

      expect(onboardingPlan(OPTIONS, stored, BUILTIN).choices.hard_rules).toEqual({
        kind: 'preset',
        tier: 'balanced',
      });
    });

    it('fills every task from a preset the user picked', () => {
      const draft = onboardingPlan(OPTIONS, CHOSEN, { ...BUILTIN, tier: 'quality' });

      expect(usedTier(draft)).toBe('quality');
    });

    it('leaves the CV tasks off where they are, until the advice is switched on', () => {
      const stored = withTasks(BALANCED, offChoice('cv_review'), offChoice('cv_fit'));

      expect(adviceOn(stored, BUILTIN)).toBe(false);
      expect(onboardingPlan(OPTIONS, stored, BUILTIN).choices.cv_review).toEqual({ kind: 'off' });
      expect(
        onboardingPlan(OPTIONS, stored, { ...BUILTIN, cvAdvice: true }).choices.cv_review,
      ).toEqual({ kind: 'preset', tier: 'balanced' });
    });

    it('keeps the preset of the other tasks for a CV task switched on again', () => {
      const quality = withTasks(BALANCED, ...TASKS.map((task) => presetChoice(task, 'quality')));
      const stored = withTasks(quality, offChoice('cv_review'), offChoice('cv_fit'));
      expect(adviceOn(stored, BUILTIN)).toBe(false);

      const draft = onboardingPlan(OPTIONS, stored, { ...BUILTIN, cvAdvice: true });

      expect(usedTier(draft)).toBe('quality');
      expect(draft.choices.cv_review).toEqual({ kind: 'preset', tier: 'quality' });
      expect(markedTier(stored, null)).toBe('quality');
    });

    it('marks no preset once the tasks have their own choices', () => {
      expect(markedTier(CHOSEN, null)).toBeNull();
      expect(markedTier(BALANCED, null)).toBe('balanced');
      expect(markedTier(EMPTY, null)).toBe('balanced');
    });
  });
});

describe('who gets the CV at the end of Onboarding', () => {
  it('is the provider of the CV review', () => {
    expect(cvRecipient(OPTIONS, EMPTY, BUILTIN)?.name).toBe('Anthropic');
  });

  it.each<[string, AiAnswers, typeof OPTIONS]>([
    ['the agent', { ...BUILTIN, chosenMode: 'agent' }, OPTIONS],
    ['no key', BUILTIN, NO_KEY],
    ['no advice', { ...BUILTIN, cvAdvice: false }, OPTIONS],
    ['no CV', { ...BUILTIN, cv: 'none' }, OPTIONS],
  ])('is nobody with %s', (_, answers, options) => {
    expect(cvRecipient(options, EMPTY, answers)).toBeNull();
  });
});
