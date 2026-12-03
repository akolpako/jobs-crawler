import { DuplicateDecision, JournalVerdict, PairSignals } from '../api/duplicate';
import { PillTone } from '../shared/pill/pill';

/** Below this containment a text says nothing on its own: the server's lower bound of a similar pair. */
const SIMILAR_CONTAINMENT = 0.6;

const DAY = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const DAY_TIME = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
});

const VERDICTS: Readonly<Record<JournalVerdict, { name: string; tone: PillTone }>> = {
  merged: { name: 'Merged', tone: 'violet' },
  merged_hidden: { name: 'Merged, hidden', tone: 'violet' },
  parallel: { name: 'Parallel', tone: 'neutral' },
  reposted: { name: 'Reposted', tone: 'neutral' },
  doubtful: { name: 'Possible duplicate', tone: 'neutral' },
  none: { name: 'No duplicate', tone: 'neutral' },
  not_duplicate: { name: 'Not a duplicate', tone: 'neutral' },
  split: { name: 'Split', tone: 'warn' },
};

/** What the entry of a user says: the verdict in lower case. */
const USER_WORDS: Readonly<Record<JournalVerdict, string>> = {
  merged: 'merged',
  merged_hidden: 'merged',
  parallel: 'parallel',
  reposted: 'reposted',
  doubtful: 'possible duplicate',
  none: 'no duplicate',
  not_duplicate: 'not a duplicate',
  split: 'split',
};

const TITLES: Readonly<Record<string, string>> = {
  same: 'same title',
  compatible: 'titles alike',
  different: 'titles differ',
};

const PLACES: Readonly<Record<string, string>> = {
  same: 'same place',
  contains: 'one place holds the other',
  same_region: 'same region, other city',
  different: 'other place',
  unknown: 'place not given',
  unresolved: 'place not recognised yet',
};

/** What a rule adds to the signals: the reason of a verdict the numbers alone do not explain. */
const RULES: Readonly<Record<string, string>> = {
  strong_reference: 'Same reference number: one posting.',
  parallel_place: 'One text in two places: two positions.',
  parallel_veto: 'One text for another level or number: two positions.',
  similar_title: 'Same title, the text not alike enough to merge.',
  none_short_text: 'Too little text to compare.',
  none_place: 'The places do not allow a merge.',
  none_veto: 'Another level or reference number: no merge.',
};

/** The verdict as a pill: `Possible duplicate`, `Merged`. */
export function verdictPill(verdict: JournalVerdict): { text: string; tone: PillTone } {
  const words = VERDICTS[verdict];
  return { text: words.name, tone: words.tone };
}

/** `95%`. */
export function percent(share: number): string {
  return `${Math.round(share * 100)}%`;
}

/** `13 Nov`. */
export function decisionDay(at: string): string {
  return DAY.format(new Date(at));
}

/** `13 Nov, 07:02`. */
export function decisionTime(at: string): string {
  return DAY_TIME.format(new Date(at));
}

/** `You` or `System`. */
export function decidedBy(decision: DuplicateDecision): string {
  return decision.by === 'system' ? 'System' : 'You';
}

/** `Text 74% contained, below 90%.`, or that the texts are too short to say anything. */
export function textWords(signals: PairSignals, threshold: number): string {
  if (Math.min(...signals.words) < 100 && signals.reference !== 'same') {
    return `Text too short to compare (${Math.min(...signals.words)} words).`;
  }
  const contained = `Text ${percent(signals.containment)} contained`;
  if (signals.containment >= threshold)
    return `${contained}, from ${percent(threshold)} it merges.`;
  const bound = signals.containment >= SIMILAR_CONTAINMENT ? threshold : SIMILAR_CONTAINMENT;
  return `${contained}, below ${percent(bound)}.`;
}

/** `Same title, same place, other site.` with a level and a reference number when they speak. */
function pairWords(signals: PairSignals): string {
  const parts = [TITLES[signals.title] ?? signals.title];
  if (signals.levelConflict) parts.push('another level');
  if (signals.reference === 'same') parts.push('same reference number');
  if (signals.reference === 'differs') parts.push('other reference numbers');
  parts.push(PLACES[signals.place] ?? signals.place, siteWords(signals));
  const sentence = parts.join(', ');
  return sentence.charAt(0).toUpperCase() + sentence.slice(1) + '.';
}

function siteWords(signals: PairSignals): string {
  if (!signals.sameSite)
    return signals.otherStatus === 'closed' ? 'other site, the earlier one closed' : 'other site';
  if (signals.otherStatus === 'rejected') return 'same site, the earlier one rejected by you';
  return signals.otherListed
    ? 'same site, both listed'
    : 'same site, the earlier one no longer listed';
}

/**
 * Why the pair was decided so, in words: the user's call by its verdict, the server's by its signals and rule
 * (`Text 74% contained, below 90%. Titles differ, same place, other site.`).
 */
export function decisionSentence(decision: DuplicateDecision): string {
  const signals = decision.signals;
  if (decision.by !== 'system' || signals === null) {
    return `${decision.by === 'agent' ? 'The agent, on your word' : 'You'}: ${USER_WORDS[decision.verdict]}.`;
  }
  const rule = RULES[decision.rule];
  return [textWords(signals, decision.threshold ?? 1), pairWords(signals), rule]
    .filter(Boolean)
    .join(' ');
}

/** The short numbers of a pair: `74% contained · other site`; `decided by you` when only the user decided. */
export function decisionNumbers(signals: PairSignals | null): string {
  if (signals === null) return 'decided by you';
  return `${percent(signals.containment)} contained · ${signals.sameSite ? 'same site' : 'other site'}`;
}

/** A tie made before the journal of decisions: only its similarity of that day is known. */
export function beforeTheLog(similarity: number): string {
  return `Decided before the log: ${percent(similarity)} similar.`;
}
