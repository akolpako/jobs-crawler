import {
  ADD_WORK_PERMIT,
  DROP_FULLSTACK,
  HEAVIER_COMMUTE,
  STRICTER_LANGUAGE,
} from './proposal-testing';
import {
  changeHunks,
  fieldsKept,
  headline,
  onlyWeightsOrLabels,
  ruleFields,
  wordDiff,
} from './proposal-words';
import { CATALOGS } from '../i18n/i18n-testing';

const WORDS = CATALOGS.en.settings.proposals.words;

describe('headline', () => {
  it.each([
    [DROP_FULLSTACK, 'Remove “fullstack” from the pass words'],
    [
      { ...DROP_FULLSTACK, target: 'title_fail', op: 'add', before: null, after: 'sap' },
      'Add “sap” to the fail words',
    ],
    [STRICTER_LANGUAGE, 'Change the hard rule Language'],
    [ADD_WORK_PERMIT, 'Add the hard rule Work permit'],
    [HEAVIER_COMMUTE, 'Change the minus Commute'],
  ] as const)('says what %o changes', (change, words) => {
    expect(headline(WORDS, change)).toBe(words);
  });
});

describe('headline in German', () => {
  it('starts with a capital when the kind of the rule comes first', () => {
    expect(headline(CATALOGS.de.settings.proposals.words, STRICTER_LANGUAGE)).toBe(
      'Harte Regel Language ändern',
    );
  });
});

describe('ruleFields', () => {
  it('gives an update only the fields that change, and counts the rest', () => {
    expect(ruleFields(WORDS, HEAVIER_COMMUTE)).toEqual([
      { name: 'Weight', before: '−1', after: '−2' },
    ]);
    expect(fieldsKept(HEAVIER_COMMUTE)).toBe(2);
  });

  it('gives an added rule the fields it has', () => {
    expect(ruleFields(WORDS, ADD_WORK_PERMIT)).toEqual([
      { name: 'Name', before: '', after: 'Work permit' },
      { name: 'Unclear when', before: '', after: 'A Swiss work permit is asked for' },
    ]);
  });
});

describe('onlyWeightsOrLabels', () => {
  it.each([
    [HEAVIER_COMMUTE, true],
    [STRICTER_LANGUAGE, false],
    [ADD_WORK_PERMIT, false],
    [DROP_FULLSTACK, false],
  ] as const)('tells a rescore from a new evaluation for %o', (change, only) => {
    expect(onlyWeightsOrLabels(change)).toBe(only);
  });
});

describe('wordDiff', () => {
  it('marks the words only one side has, punctuation apart', () => {
    expect(wordDiff('required, or listed', 'required')).toEqual([
      { text: 'required', changed: false },
      { text: ', or listed', changed: true },
    ]);
    expect(wordDiff('a b c', 'a x c')).toEqual([
      { text: 'a ', changed: false },
      { text: 'b', changed: true },
      { text: ' c', changed: false },
    ]);
  });
});

describe('changeHunks', () => {
  it('keeps a few shared words around the change and cuts the rest', () => {
    expect(
      changeHunks(
        'German C1 or Swiss German required in the job',
        'German C2 or Swiss German required in the job',
      ),
    ).toEqual([
      { text: 'German ', kind: 'same' },
      { text: 'C1', kind: 'del' },
      { text: 'C2', kind: 'ins' },
      { text: ' or Swiss German required …', kind: 'same' },
    ]);
  });

  it('puts a text in where there was none', () => {
    expect(changeHunks('', 'Office days')).toEqual([{ text: 'Office days', kind: 'ins' }]);
  });
});
