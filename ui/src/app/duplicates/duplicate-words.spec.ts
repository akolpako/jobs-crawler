import { DuplicateDecision, JournalVerdict, PairSignals } from '../api/duplicate';
import {
  beforeTheLog,
  decisionNumbers,
  decisionSentence,
  textWords,
  verdictPill,
} from './duplicate-words';
import { signals, systemDecision, userDecision } from './test-data';

describe('duplicate words', () => {
  it.each<[JournalVerdict, string, string]>([
    ['merged', 'Merged', 'violet'],
    ['merged_hidden', 'Merged, hidden', 'violet'],
    ['parallel', 'Parallel', 'neutral'],
    ['reposted', 'Reposted', 'neutral'],
    ['doubtful', 'Possible duplicate', 'neutral'],
    ['none', 'No duplicate', 'neutral'],
    ['not_duplicate', 'Not a duplicate', 'neutral'],
    ['split', 'Split', 'warn'],
  ])('names the verdict %s', (verdict, text, tone) => {
    expect(verdictPill(verdict)).toEqual({ text, tone });
  });

  it.each([
    [0.95, 'Text 95% contained, from 90% it merges.'],
    [0.74, 'Text 74% contained, below 90%.'],
    [0.41, 'Text 41% contained, below 60%.'],
  ])('measures a text contained %f against the bounds', (containment, words) => {
    expect(textWords(signals({ containment }), 0.9)).toBe(words);
  });

  it('says a text is too short to compare unless the reference number speaks', () => {
    expect(textWords(signals({ words: [80, 400] }), 0.9)).toBe(
      'Text too short to compare (80 words).',
    );
    expect(textWords(signals({ words: [80, 400], reference: 'same' }), 0.9)).toBe(
      'Text 95% contained, from 90% it merges.',
    );
  });

  it('explains a decision of the server by its signals', () => {
    expect(decisionSentence(systemDecision())).toBe(
      'Text 95% contained, from 90% it merges. Same title, same place, other site.',
    );
  });

  it.each<[DuplicateDecision['rule'], Partial<PairSignals>, string]>([
    [
      'parallel_place',
      { sameSite: true, place: 'same_region' },
      'Text 95% contained, from 90% it merges. Same title, same region, other city, same site, both listed. One text in two places: two positions.',
    ],
    [
      'none_veto',
      { levelConflict: true, title: 'compatible' },
      'Text 95% contained, from 90% it merges. Titles alike, another level, same place, other site. Another level or reference number: no merge.',
    ],
    [
      'strong_reference',
      { reference: 'same', otherStatus: 'closed' },
      'Text 95% contained, from 90% it merges. Same title, same reference number, same place, other site, the earlier one closed. Same reference number: one posting.',
    ],
    [
      'similar_title',
      { containment: 0.5, sameSite: true, otherListed: false, place: 'unresolved' },
      'Text 50% contained, below 60%. Same title, place not recognised yet, same site, the earlier one no longer listed. Same title, the text not alike enough to merge.',
    ],
  ])('adds what the rule %s says', (rule, read, sentence) => {
    expect(decisionSentence(systemDecision({ rule, signals: signals(read) }))).toBe(sentence);
  });

  it('says what the user decided', () => {
    expect(decisionSentence(userDecision({ verdict: 'not_duplicate' }))).toBe(
      'You: not a duplicate.',
    );
    expect(decisionSentence(userDecision({ by: 'agent', verdict: 'split' }))).toBe(
      'The agent, on your word: split.',
    );
  });

  it('gives the short numbers of a pair', () => {
    expect(decisionNumbers(signals())).toBe('95% contained · other site');
    expect(decisionNumbers(null)).toBe('decided by you');
  });

  it('says a tie made before the log by its similarity', () => {
    expect(beforeTheLog(0.88)).toBe('Decided before the log: 88% similar.');
  });
});
