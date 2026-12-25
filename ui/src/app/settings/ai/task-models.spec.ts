import { toDraft } from './plan-draft';
import {
  BALANCED,
  EMPTY,
  fixedTask,
  HAIKU,
  offChoice,
  OPTIONS,
  SONNET,
  taskOption,
  UNPRICED,
  withProvider,
  withTasks,
} from './plan-testing';
import {
  chosenModel,
  fixedChoice,
  lacksWebSearch,
  money,
  sentTo,
  taskCost,
  totalCost,
} from './task-models';

const DRAFT = toDraft(BALANCED);

describe('the model of a choice', () => {
  it('is the one the preset gives the task', () => {
    const chosen = chosenModel(OPTIONS, 'rating', { kind: 'preset', tier: 'balanced' });

    expect(chosen).toMatchObject({ id: SONNET.id, name: 'Sonnet 5.5', effort: 'medium' });
  });

  it('names the model a preset stands in for', () => {
    const tasks = [{ task: 'rating' as const, model: HAIKU.id, insteadOf: SONNET.id }];
    const options = { ...OPTIONS, presets: [{ tier: 'balanced' as const, tasks }] };

    const chosen = chosenModel(options, 'rating', { kind: 'preset', tier: 'balanced' });

    expect(chosen?.insteadOf).toBe('claude-sonnet-5-5');
  });

  it('names a replaced model and a gone one the key does not list', () => {
    const tasks = [{ task: 'rating' as const, model: HAIKU.id, insteadOf: 'claude-sonnet-5' }];
    const options = { ...OPTIONS, presets: [{ tier: 'balanced' as const, tasks }] };

    const preset = chosenModel(options, 'rating', { kind: 'preset', tier: 'balanced' });
    const fixed = chosenModel(options, 'rating', {
      kind: 'fixed',
      provider: 'anthropic',
      model: 'claude-sonnet-5',
      effort: 'high',
    });

    expect([preset?.insteadOf, fixed?.name]).toEqual(['Sonnet 5', 'Sonnet 5']);
  });

  it('is none when the preset has no model for the task', () => {
    const options = { ...OPTIONS, presets: [] };

    expect(chosenModel(options, 'rating', { kind: 'preset', tier: 'balanced' })).toBeNull();
  });

  it.each([
    { read: '2026-09-29T08:00:00Z', gone: true },
    { read: null, gone: false },
  ])('is gone only when the provider has said what it offers: $read', ({ read, gone }) => {
    const chosen = chosenModel(withProvider({ modelsAsOf: read }), 'rating', {
      kind: 'fixed',
      provider: 'anthropic',
      model: 'claude-old',
      effort: 'high',
    });

    expect(chosen).toMatchObject({ name: 'claude-old', gone });
  });

  it('keeps the effort where the new model has it, else takes its own', () => {
    const plain = { ...HAIKU, efforts: [], defaultEffort: null };

    expect(fixedChoice('anthropic', SONNET, 'high')).toMatchObject({ effort: 'high' });
    expect(fixedChoice('anthropic', SONNET, 'max')).toMatchObject({ effort: 'medium' });
    expect(fixedChoice('anthropic', plain, 'high')).toMatchObject({ effort: null });
  });

  it('lacks web search only for the task that needs it', () => {
    const [provider] = OPTIONS.providers;
    const blind = { ...SONNET, webSearch: false };

    expect(lacksWebSearch(taskOption('company_briefs'), provider, blind)).toBe(true);
    expect(lacksWebSearch(taskOption('company_briefs'), provider, SONNET)).toBe(false);
    expect(lacksWebSearch(taskOption('rating'), provider, blind)).toBe(false);
  });
});

describe('the cost', () => {
  it('of a task is the figure of its model, unknown without a price and none without a figure', () => {
    expect(taskCost(taskOption('rating'), SONNET)).toBe(0.5);
    expect(taskCost(taskOption('rating'), UNPRICED)).toBe('unknown');
    expect(taskCost(taskOption('card_check'), SONNET)).toBeNull();
    expect(taskCost(taskOption('rejection_check'), SONNET)).toBeNull();
  });

  it('of a run leaves out the tasks that are off and those of one call', () => {
    const draft = toDraft(withTasks(BALANCED, offChoice('company_briefs')));

    expect(totalCost(OPTIONS, draft)).toEqual({ usd: 1.5, unknown: 0 });
  });

  it('of a run counts the tasks without a price beside the sum', () => {
    const options = withProvider({ models: [SONNET, UNPRICED] });
    const draft = toDraft(withTasks(BALANCED, fixedTask('company_briefs', UNPRICED.id)));

    expect(totalCost(options, draft)).toEqual({ usd: 1.5, unknown: 1 });
  });

  it('of a run counts a model the provider no longer offers as without a price', () => {
    const draft = toDraft(withTasks(BALANCED, fixedTask('company_briefs', 'claude-old')));

    expect(totalCost(OPTIONS, draft)).toEqual({ usd: 1.5, unknown: 1 });
  });

  it('is none for a run without models and for one left to the agent', () => {
    expect(totalCost(OPTIONS, toDraft(EMPTY))).toBeNull();
    expect(totalCost(OPTIONS, { ...DRAFT, evaluate: 'agent' })).toBeNull();
  });

  it.each([
    [0.004, '< $0.01'],
    [0.01, '$0.01'],
    [2.345, '$2.35'],
  ])('%s is written %s', (usd, words) => {
    expect(money(usd)).toBe(words);
  });
});

describe('the data sent to a provider', () => {
  it('follows the tasks that use it', () => {
    expect(sentTo(OPTIONS, DRAFT, 'anthropic')).toEqual([
      'cards',
      'texts',
      'criteria',
      'companies',
      'cv',
    ]);
    expect(sentTo(OPTIONS, toDraft(EMPTY), 'anthropic')).toEqual([]);
  });

  it('leaves out a stage done by the agent', () => {
    const draft = { ...DRAFT, evaluate: 'agent' as const, prepare: 'agent' as const };

    expect(sentTo(OPTIONS, draft, 'anthropic')).toEqual(['cards', 'criteria']);
  });
});
