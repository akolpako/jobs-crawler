import { en } from '../i18n/en';
import { decidedBy, quoteCite, rulesBadge, statusPill } from './status-words';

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
});
