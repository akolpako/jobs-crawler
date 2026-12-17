import { en } from '../i18n/en';
import {
  byBuiltIn,
  decidedBy,
  filteredByCard,
  quoteCite,
  rulesBadge,
  statusPill,
} from './status-words';

const WORDS = en.shared;

describe('statusPill', () => {
  it('takes the words of a status from the catalog', () => {
    expect(
      statusPill({ ...WORDS, status: { ...WORDS.status, shortlisted: 'Picked' } }, 'shortlisted'),
    ).toEqual({
      text: 'Picked',
      tone: 'violet',
    });
  });

  it('spells out a status the catalog does not know by its key', () => {
    expect(statusPill(WORDS, 'on_hold')).toEqual({ text: 'On hold', tone: 'neutral' });
  });
});

describe('the words of a filtered vacancy', () => {
  it('say who decided and at which step', () => {
    expect([
      decidedBy(WORDS, { verdict: 'reject', step: 'rating', rules: [], unconfirmed: [] }),
      quoteCite(WORDS, 'language', 'filter'),
      rulesBadge(WORDS, []),
    ]).toEqual(['agent, rating step', 'Language · filter step', 'Unknown']);
  });

  it('name the check of the card, and caption its quote with the rule alone', () => {
    const filter = { verdict: 'reject', step: 'card', rules: [], unconfirmed: [] } as const;

    expect([
      filteredByCard({ ...filter, rules: [], unconfirmed: [] }),
      decidedBy(WORDS, { ...filter, rules: [], unconfirmed: [] }, true),
      quoteCite(WORDS, 'level', 'card'),
    ]).toEqual([true, 'card check', 'Level']);
  });

  it('leave the step out of a quote caption when told to', () => {
    expect(quoteCite(WORDS, 'language', null)).toBe('Language');
  });
});

describe('the words of a vacancy a built-in run decided', () => {
  const change = (to: 'filtered' | 'passed' | 'new', by: 'agent' | 'built_in') => ({
    at: '2026-12-05T10:00:00Z',
    from: null,
    to,
    by,
    rules: [],
    closedReason: null,
  });

  it('name the built-in run at its step', () => {
    expect([
      decidedBy(WORDS, { verdict: 'reject', step: 'filter', rules: [], unconfirmed: [] }, true),
      decidedBy(WORDS, { verdict: 'reject', step: 'rating', rules: [], unconfirmed: [] }, true),
    ]).toEqual(['built-in run, filter step', 'built-in run, rating step']);
  });

  it('follow the last move to the status', () => {
    const history = [
      change('passed', 'built_in'),
      change('new', 'agent'),
      change('new', 'built_in'),
    ];

    expect([
      byBuiltIn({ history }, 'new'),
      byBuiltIn({ history: history.slice(0, 2) }, 'new'),
      byBuiltIn({ history }, 'filtered'),
    ]).toEqual([true, false, false]);
  });
});
