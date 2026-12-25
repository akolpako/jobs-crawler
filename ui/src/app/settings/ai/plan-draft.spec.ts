import {
  filled,
  isEmpty,
  planChanges,
  presetOf,
  rebaseDraft,
  rebaseLimits,
  released,
  toDraft,
  toLimits,
  toPlan,
  usersOf,
  withChoice,
} from './plan-draft';
import { BALANCED, EMPTY, fixedTask, offChoice, OPUS, withTasks } from './plan-testing';

const DRAFT = toDraft(BALANCED);
const LIMITS = toLimits(BALANCED);
const MIXED = withTasks(BALANCED, fixedTask('rating', OPUS.id, 'high'), offChoice('translation'));

describe('the draft of the plan', () => {
  it.each([BALANCED, EMPTY, MIXED])('is stored back as it was read', (plan) => {
    expect(toPlan(toDraft(plan), toLimits(plan), plan.version)).toEqual(plan);
  });

  it('counts each stage, task and limit changed', () => {
    const draft = withChoice({ ...DRAFT, evaluate: 'agent' }, 'rating', { kind: 'off' });

    expect(planChanges(BALANCED, DRAFT, LIMITS)).toBe(0);
    expect(planChanges(BALANCED, draft, { vacancies: 50, cost: null })).toBe(4);
  });

  it('is on a preset while every task follows it', () => {
    expect(presetOf(filled(DRAFT, 'quality'))).toBe('quality');
    expect(presetOf(toDraft(MIXED))).toBeNull();
    expect(presetOf(toDraft(EMPTY))).toBeNull();
  });

  it('is empty while no task has a model', () => {
    expect(isEmpty(toDraft(EMPTY))).toBe(true);
    expect(isEmpty(DRAFT)).toBe(false);
  });

  it('keeps what the user changed over a newer plan and takes the rest from it', () => {
    const mine = withChoice(DRAFT, 'rating', { kind: 'preset', tier: 'quality' });
    const now = { ...withTasks(BALANCED, offChoice('translation')), prepare: 'agent' as const };

    const draft = rebaseDraft(BALANCED, mine, now);

    expect(draft.prepare).toBe('agent');
    expect(draft.choices.rating).toEqual({ kind: 'preset', tier: 'quality' });
    expect(draft.choices.translation).toEqual({ kind: 'off' });
  });

  it('keeps a typed limit over a newer plan and takes the other one from it', () => {
    const now = { ...BALANCED, limits: { vacanciesPerStage: 20, costUsd: 9 } };

    expect(rebaseLimits(BALANCED, { vacancies: 100, cost: 2 }, now)).toEqual({
      vacancies: 20,
      cost: 2,
    });
  });

  it('without a provider has its tasks off, or without a choice where they may not be off', () => {
    const draft = released(DRAFT, 'anthropic', (task) => task !== 'rating');

    expect(draft.choices.rating).toEqual({ kind: 'unset' });
    expect(draft.choices.translation).toEqual({ kind: 'off' });
    expect(usersOf('anthropic', draft)).toEqual([]);
  });

  it('counts the tasks of a stage left to the agent among the users of a provider', () => {
    expect(usersOf('anthropic', { ...DRAFT, evaluate: 'agent' })).toContain('rating');
  });
});
