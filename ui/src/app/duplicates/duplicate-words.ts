import { DuplicateDecision, JournalVerdict, PairSignals } from '../api/duplicate';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { PillTone } from '../shared/pill/pill';

/** Below this containment a text says nothing on its own: the server's lower bound of a similar pair. */
const SIMILAR_CONTAINMENT = 0.6;

type Words = Catalog['duplicates'];

const TONES: Readonly<Record<JournalVerdict, PillTone>> = {
  merged: 'violet',
  merged_hidden: 'violet',
  parallel: 'neutral',
  reposted: 'neutral',
  doubtful: 'neutral',
  none: 'neutral',
  not_duplicate: 'neutral',
  split: 'warn',
};

/** The verdict as a pill: `Possible duplicate`, `Merged`. */
export function verdictPill(w: Words, verdict: JournalVerdict): { text: string; tone: PillTone } {
  return { text: w.verdicts[verdict], tone: TONES[verdict] };
}

/** `95%`. */
export function percent(share: number): string {
  return `${Math.round(share * 100)}%`;
}

/** `13 Nov`. */
export function decisionDay(f: Formats, at: string): string {
  return f.dayMonth(new Date(at));
}

/** `13 Nov, 07:02`. */
export function decisionTime(f: Formats, at: string): string {
  return f.dayTime(new Date(at));
}

/** `You` or `System`. */
export function decidedBy(w: Words, decision: DuplicateDecision): string {
  return decision.by === 'system' ? w.system : w.you;
}

/** `Text 74% contained, below 90%.`, or that the texts are too short to say anything. */
export function textWords(w: Words, signals: PairSignals, threshold: number): string {
  if (Math.min(...signals.words) < 100 && signals.reference !== 'same') {
    return w.tooShort(Math.min(...signals.words));
  }
  const contained = w.contained(percent(signals.containment));
  if (signals.containment >= threshold) return w.mergesFrom(contained, percent(threshold));
  const bound = signals.containment >= SIMILAR_CONTAINMENT ? threshold : SIMILAR_CONTAINMENT;
  return w.below(contained, percent(bound));
}

/** `Same title, same place, other site.` with a level and a reference number when they speak. */
function pairWords(w: Words, signals: PairSignals): string {
  const parts = [w.titles[signals.title] ?? signals.title];
  if (signals.levelConflict) parts.push(w.anotherLevel);
  if (signals.reference === 'same') parts.push(w.sameReference);
  if (signals.reference === 'differs') parts.push(w.otherReferences);
  parts.push(w.places[signals.place] ?? signals.place, siteWords(w, signals));
  const sentence = parts.join(', ');
  return sentence.charAt(0).toUpperCase() + sentence.slice(1) + '.';
}

function siteWords(w: Words, signals: PairSignals): string {
  if (!signals.sameSite) return signals.otherStatus === 'closed' ? w.otherSiteClosed : w.otherSite;
  if (signals.otherStatus === 'rejected') return w.sameSiteRejected;
  return signals.otherListed ? w.sameSiteListed : w.sameSiteUnlisted;
}

/**
 * Why the pair was decided so, in words: the user's call by its verdict, the server's by its signals and rule
 * (`Text 74% contained, below 90%. Titles differ, same place, other site.`).
 */
export function decisionSentence(w: Words, decision: DuplicateDecision): string {
  const signals = decision.signals;
  if (decision.by !== 'system' || signals === null) {
    return `${decision.by === 'agent' ? w.agentOnYourWord : w.you}: ${w.userWords[decision.verdict]}.`;
  }
  const rule = w.rules[decision.rule];
  return [textWords(w, signals, decision.threshold ?? 1), pairWords(w, signals), rule]
    .filter(Boolean)
    .join(' ');
}

/** The text under a decision in a journal whose status already says who decided what: none for the user's own. */
export function decisionNote(w: Words, decision: DuplicateDecision): string {
  return decision.by === 'user' ? '' : decisionSentence(w, decision);
}

/** The short numbers of a pair: `74% contained · other site`; `decided by you` when only the user decided. */
export function decisionNumbers(w: Words, signals: PairSignals | null): string {
  if (signals === null) return w.decidedByYou;
  return w.numbers(percent(signals.containment), signals.sameSite ? w.sameSite : w.otherSite);
}

/** A tie made before the journal of decisions: only its similarity of that day is known. */
export function beforeTheLog(w: Words, similarity: number): string {
  return w.beforeTheLog(percent(similarity));
}
