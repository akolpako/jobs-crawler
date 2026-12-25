import { CardCheckOutcome } from '../api/run';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { cardCheckFacts, cardCheckProblem } from './card-check';
import { cardCheck, run } from './test-data';

const WORDS = {
  w: en.collect,
  f: new Formats('en-GB'),
  providers: en.settings.ai.providers,
};
const names = (source: string | null) =>
  ({ jobsch: 'jobs.ch', linkedin: 'LinkedIn' })[source ?? ''] ?? '—';

const NOTHING = cardCheck({
  model: null,
  usage: [],
  judged: 0,
  rejected: 0,
  deferred: 0,
  unanswered: 0,
  outcome: 'no_key',
  costUsd: 0,
});

describe('cardCheckFacts', () => {
  it('counts the cards and says the model, the tokens sent with the cached ones and the cost', () => {
    const facts = cardCheckFacts(WORDS, [run({ cardCheck: cardCheck() })], names);

    expect(facts).toEqual([
      {
        id: 'r1',
        pairs: [
          { label: 'Checked', value: '30' },
          { label: 'Filtered', value: '12' },
          { label: 'Deferred', value: '3' },
          { label: 'Unanswered', value: '1' },
          { label: 'Model', value: 'claude-haiku-4-5' },
          { label: 'Tokens', value: '12.4k in, 900 out' },
          { label: 'Cost', value: '$0.02' },
        ],
      },
    ]);
  });

  it('leaves out the zeros and a cost the server does not know', () => {
    const check = cardCheck({ rejected: 0, deferred: 0, unanswered: 0, costUsd: null });

    const [block] = cardCheckFacts(WORDS, [run({ cardCheck: check })], names);

    expect(block.pairs.map((pair) => pair.label)).toEqual(['Checked', 'Model', 'Tokens']);
  });

  it('names the source of each check of a start with several sources', () => {
    const runs = [run(), run({ id: 'r2', source: 'linkedin', cardCheck: cardCheck() })];

    const facts = cardCheckFacts(WORDS, runs, names);

    expect(facts.map((block) => block.pairs[0])).toEqual([{ label: 'Source', value: 'LinkedIn' }]);
  });

  it('has no block for a run without a check or whose check did nothing', () => {
    expect(cardCheckFacts(WORDS, [run(), run({ cardCheck: NOTHING })], names)).toEqual([]);
  });
});

describe('cardCheckProblem', () => {
  const problem = (outcome: CardCheckOutcome | null, errors: string[] = []) =>
    cardCheckProblem(WORDS, run({ errors, cardCheck: cardCheck({ outcome }) }), 'jobs.ch');

  it.each(['done', null] as const)('says nothing of a check that is %s', (outcome) => {
    expect(problem(outcome)).toEqual([]);
  });

  it('says nothing of a run without a check', () => {
    expect(cardCheckProblem(WORDS, run(), 'jobs.ch')).toEqual([]);
  });

  it.each([
    ['limit_cards', 'cards'],
    ['limit_cost', 'money'],
    ['limit_time', 'time'],
  ] as const)('tells %s for information, without a button', (outcome, of) => {
    expect(problem(outcome)).toEqual([
      {
        status: 'info',
        label: 'Worth knowing',
        text: `jobs.ch: the card check reached its limit of ${of} for one run.`,
      },
    ]);
  });

  it.each([
    ['no_key', 'Add key'],
    ['model_unavailable', 'Choose models'],
    ['price_unknown', 'Choose models'],
  ] as const)('offers the AI settings after %s', (outcome, fix) => {
    expect(problem(outcome)).toEqual([
      expect.objectContaining({ status: 'warn', fix, link: '/settings/ai' }),
    ]);
  });

  it('puts what the server wrote of a failed request in brackets', () => {
    const errors = ['jobsch card check: Anthropic is not available'];

    expect(problem('provider_error', errors)).toEqual([
      {
        status: 'warn',
        text: 'jobs.ch: the card check stopped, the request to Anthropic failed (Anthropic is not available).',
      },
    ]);
  });

  it('names no provider for a failed request of a run that has none recorded', () => {
    const check = cardCheck({ outcome: 'provider_error', provider: null });

    expect(cardCheckProblem(WORDS, run({ cardCheck: check }), 'jobs.ch')[0].text).toBe(
      'jobs.ch: the card check stopped, the request to the model provider failed.',
    );
  });

  it.each(['provider_error', 'malformed_reply'] as const)('says %s in words', (outcome) => {
    expect(problem(outcome)[0].text).toMatch(/^jobs\.ch: the card check stopped, .*[^)]\.$/);
  });
});
