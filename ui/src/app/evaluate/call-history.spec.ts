import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';
import { ModelCall } from '../api/model-calls';
import { otherPlacesCalls, retryPairs, vacancyAttempts } from './call-history';
import { modelCallOf } from './test-data';

const QUOTE_TOO_LONG = 'quote is longer than 300 characters';
const FIRST = modelCallOf({
  asked: ['vacancy-1', 'vacancy-2', 'vacancy-3'],
  returned: 3,
  accepted: ['vacancy-2', 'vacancy-3'],
  errors: [
    { vacancyId: 'vacancy-1', kind: 'part_shape', problem: QUOTE_TOO_LONG },
    { vacancyId: 'vacancy-1', kind: 'places', problem: 'no such place' },
  ],
});
const CORRECTION = modelCallOf({
  id: 'call-2',
  attempt: 2,
  cause: 'correction',
  asked: ['vacancy-1'],
  returned: 0,
  accepted: [],
  missing: ['vacancy-1'],
  answerUntil: null,
});
const BROKE_OFF = modelCallOf({
  id: 'call-3',
  attempt: 3,
  cause: 'correction',
  asked: ['vacancy-1'],
  returned: 0,
  accepted: [],
  failure: 'rate_limited',
});
const RATING = modelCallOf({ id: 'call-4', stage: 'rating', asked: ['vacancy-1'] });
const CALLS = [FIRST, CORRECTION, BROKE_OFF, RATING];
const NO_ANSWER = { key: 'musterlingen', problem: 'no answer under its key' };
const UNKNOWN_PLACE = { key: 'beispielstadt', problem: 'no such place' };
const WITH_WRONG_PLACES = modelCallOf({
  id: 'call-5',
  places: { asked: 3, answered: 1, wrong: [NO_ANSWER, UNKNOWN_PLACE] },
});
const PLACES_ONLY = modelCallOf({
  id: 'call-6',
  attempt: 2,
  cause: 'correction',
  asked: [],
  returned: 0,
  accepted: [],
  places: { asked: 1, answered: 0, wrong: [NO_ANSWER] },
});
const WITHOUT_PLACES = { ...modelCallOf(), places: undefined } as unknown as ModelCall;
const TOKENS = { input: 12400, output: 980, cacheWrite: 0, cacheRead: 0 };

describe('vacancyAttempts', () => {
  it('names the check of a rejection', () => {
    const check = modelCallOf({ attempt: 2, cause: 'rejection_check', asked: ['vacancy-1'] });

    const attempts = vacancyAttempts(en.evaluate.runs.history, [check], 'vacancy-1', 'filter');

    expect(attempts.map((attempt) => attempt.head)).toEqual(['Attempt 2, rejection check']);
  });

  it('tells per call of one step what came back and what became of the vacancy', () => {
    expect(vacancyAttempts(en.evaluate.runs.history, CALLS, 'vacancy-1', 'filter')).toEqual([
      {
        callId: 'call-1',
        head: 'Attempt 1',
        answer: 'returned 3 of 3, 1 with errors',
        fate: `this one: wrong shape: ${QUOTE_TOO_LONG}; places: no such place`,
        places: [],
        kept: true,
      },
      {
        callId: 'call-2',
        head: 'Attempt 2, correction',
        answer: 'returned 0 of 1',
        fate: 'this one: not in the answer',
        places: [],
        kept: false,
      },
      {
        callId: 'call-3',
        head: 'Attempt 3, correction',
        answer: en.evaluate.runs.history.noAnswer(en.evaluate.runs.history.failures.rate_limited),
        fate: '',
        places: [],
        kept: true,
      },
    ]);
  });

  it('says that a vacancy the model answered was taken', () => {
    expect(
      vacancyAttempts(en.evaluate.runs.history, CALLS, 'vacancy-2', 'filter').map(
        (attempt) => attempt.fate,
      ),
    ).toEqual(['this one: taken']);
  });

  it('names the places of a call whose answer was not taken', () => {
    expect(
      vacancyAttempts(en.evaluate.runs.history, [WITH_WRONG_PLACES], 'vacancy-1', 'filter').map(
        (attempt) => attempt.places,
      ),
    ).toEqual([[NO_ANSWER, UNKNOWN_PLACE]]);
  });

  it('names no place for a call without places', () => {
    expect(
      vacancyAttempts(en.evaluate.runs.history, [WITHOUT_PLACES], 'vacancy-1', 'filter').map(
        (attempt) => attempt.places,
      ),
    ).toEqual([[]]);
  });

  it('has no attempts for a vacancy no call asked about', () => {
    expect(vacancyAttempts(en.evaluate.runs.history, CALLS, 'vacancy-9', 'filter')).toEqual([]);
  });

  it.each([
    ['ru', ru, 'Попытка 2, исправление', 'вернула: 0 из 1', 'эта вакансия: нет в ответе'],
    [
      'de',
      de,
      de.evaluate.runs.history.attempt(2) + ', ' + de.evaluate.runs.history.causes.correction,
      de.evaluate.runs.history.returned(0, 1, 0),
      de.evaluate.runs.history.missing,
    ],
  ])('speaks %s', (_, catalog, head, answer, fate) => {
    expect(
      vacancyAttempts(catalog.evaluate.runs.history, [CORRECTION], 'vacancy-1', 'filter'),
    ).toEqual([{ callId: 'call-2', head, answer, fate, places: [], kept: false }]);
  });
});

describe('otherPlacesCalls', () => {
  it('gives the calls with places not taken that no vacancy lists', () => {
    expect(
      otherPlacesCalls(
        en.evaluate.runs.history,
        [FIRST, WITH_WRONG_PLACES, PLACES_ONLY],
        new Set(['call-5']),
      ),
    ).toEqual([{ callId: 'call-6', head: 'Attempt 2, correction', places: [NO_ANSWER] }]);
  });

  it('gives nothing for calls without wrong places or without places', () => {
    expect(otherPlacesCalls(en.evaluate.runs.history, [FIRST, WITHOUT_PLACES], new Set())).toEqual(
      [],
    );
  });
});

describe('retryPairs', () => {
  it('gives a row per step and reason with calls, tokens and cost', () => {
    expect(
      retryPairs(en.evaluate.runs.history, new Formats('en-GB'), en.evaluate.steps, [
        { stage: 'rating', reason: 'server_refused', calls: 2, tokens: TOKENS, costUsd: 0.05 },
        { stage: 'filter', reason: 'whole_answer', calls: 1, tokens: TOKENS, costUsd: null },
      ]),
    ).toEqual([
      { label: 'Rating · did not pass the checks', value: '2 calls · 12.4k in, 980 out · $0.05' },
      { label: 'Filter · unreadable answer', value: '1 call · 12.4k in, 980 out' },
    ]);
  });

  it('speaks Russian', () => {
    expect(
      retryPairs(ru.evaluate.runs.history, new Formats('ru'), ru.evaluate.steps, [
        { stage: 'filter', reason: 'part_shape', calls: 3, tokens: TOKENS, costUsd: null },
      ]).map((pair) => pair.label),
    ).toEqual([`${ru.evaluate.steps.filter} · неверная форма`]);
  });
});
