import { en } from '../../i18n/en';
import { Formats } from '../../i18n/i18n';
import { at, request } from '../test-data';
import { askedFor, requestRow } from './request-rows';

const FORMATS = new Formats('en-GB');
const row = (overrides: Parameters<typeof request>[0]) =>
  requestRow(en.collect, FORMATS, request(overrides));

describe('requestRow', () => {
  it('says what was asked, how it ended and the facts of the answer', () => {
    expect(row({ n: 7, sentAt: at(14, 3) })).toEqual({
      n: 7,
      time: '14:03:00',
      asked: { what: 'Java, Zurich', page: 'page 2' },
      outcome: 'Answered',
      tone: 'neutral',
      facts: ['attempt 1', 'HTTP 200', '640 ms', '10 cards'],
    });
  });

  it.each([
    ['throttled', 'Site check'],
    ['blocked', 'Blocked'],
    ['gone', 'Taken down'],
    ['unavailable', 'Unavailable'],
    ['error', 'No result'],
  ] as const)('names the outcome %s', (outcome, words) => {
    expect(row({ outcome, found: null }).outcome).toBe(words);
  });

  it('says when no answer came, without a code', () => {
    expect(row({ status: null, outcome: 'unavailable', found: null }).facts).toEqual([
      'attempt 1',
      'no answer',
      '640 ms',
    ]);
  });

  it('says a page without cards', () => {
    expect(row({ found: 0 }).facts.at(-1)).toBe('0 cards');
  });

  it.each([
    ['120', 'Retry-After 120 s'],
    [new Date(2026, 10, 16, 14, 5).toUTCString(), 'Retry-After 16 Nov, 14:05'],
    ['soon', 'Retry-After soon'],
  ])('reads Retry-After %s', (retryAfter, words) => {
    expect(row({ retryAfter, found: null }).facts.at(-1)).toBe(words);
  });

  it('shows no header names of the site', () => {
    const shown = JSON.stringify(
      row({ fabric: 'fabric-1', pop: 'pop-1', setCookieNames: ['cookie-1'] }),
    );

    expect(shown).not.toMatch(/fabric|pop-1|cookie/);
  });
});

describe('askedFor', () => {
  const w = en.collect.runs.requests;

  it('names a search without a place', () => {
    const search = { keywords: 'Java', location: null, page: 1 };
    expect(askedFor(w, request({ search }))).toEqual({ what: 'Java', page: 'page 1' });
  });

  it('names a posting by its id', () => {
    expect(askedFor(w, request({ endpoint: 'posting', target: '4711', search: null }))).toEqual({
      what: 'Posting 4711',
      page: null,
    });
  });

  it('names a search of an older run by what it kept', () => {
    expect(askedFor(w, request({ target: 'start=10', search: null }))).toEqual({
      what: 'Search, start=10',
      page: null,
    });
  });
});
