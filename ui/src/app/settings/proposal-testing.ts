import { RuleChange, RuleProposal } from '../api/proposal';

const LANGUAGE = {
  key: 'language',
  label: 'Language',
  fail: 'German or French at B2 or above explicitly required',
  unclear: 'The text is in German or French and states no language requirement',
  pass: null,
  countries: [],
};

/** Removes the pass word `fullstack`. */
export const DROP_FULLSTACK: RuleChange = {
  target: 'title_pass',
  op: 'remove',
  key: 'fullstack',
  before: 'fullstack',
  after: null,
};

/** Makes the hard rule Language reject a language listed without a level, and mark less. */
export const STRICTER_LANGUAGE: RuleChange = {
  target: 'hard_rule',
  op: 'update',
  key: 'language',
  before: LANGUAGE,
  after: {
    ...LANGUAGE,
    fail: 'German or French at B2 or above explicitly required, or listed with no level',
  },
};

/** Makes minus 3 heavier: a change of the weight only. */
export const HEAVIER_COMMUTE: RuleChange = {
  target: 'minus',
  op: 'update',
  key: '3',
  before: { n: 3, text: 'Commute: 3 office days a week', weight: -1, label: 'Commute' },
  after: { n: 3, text: 'Commute: 3 office days a week', weight: -2, label: 'Commute' },
};

/** Adds the hard rule Work permit that only marks. */
export const ADD_WORK_PERMIT: RuleChange = {
  target: 'hard_rule',
  op: 'add',
  key: null,
  before: null,
  after: {
    key: null,
    label: 'Work permit',
    fail: null,
    unclear: 'A Swiss work permit is asked for',
    pass: null,
    countries: [],
  },
};

/** A proposal waiting for the answer, from the title audit; change the fields with a spread. */
export const WAITING: RuleProposal = {
  id: 'p2',
  createdAt: '2026-11-25T22:26:00Z',
  source: 'title_audit',
  evidence: 'Pass word "fullstack" lets 21 titles through, all with another pass word.',
  evidenceCount: 21,
  change: DROP_FULLSTACK,
  previous: null,
  status: 'pending',
  decidedAt: null,
  decidedVia: null,
  reason: null,
  appliedTo: null,
  alreadyInPlace: false,
};
