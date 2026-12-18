import { CriteriaVersion, Mark, RuleText } from '../api/criteria';
import { keyLabel } from '../shared/key-label';
import type { Catalog } from '../i18n/en';
import { markHint, systemFlagLabel } from '../shared/mark-words';
import { RedFlagFact } from '../api/company';
import {
  COMPANY_BLOCKED,
  DuplicateLink,
  Finding,
  StatusChange,
  VacancyDetail,
} from '../api/vacancy';
import { chipText, JudgedRule, scoreBreakdown } from '../shared/score/score';
import { RuleChip } from '../shared/rating-why/rating-why';
import { TimelineEvent } from '../shared/timeline/timeline';

export type { RuleChip };

/** The red flags of the last 12 months before `today`: the ones the warning under the vacancy shows. */
export function recentRedFlags(flags: readonly RedFlagFact[], today: Date): RedFlagFact[] {
  const from = new Date(Date.UTC(today.getUTCFullYear() - 1, today.getUTCMonth(), 1));
  const month = from.toISOString().slice(0, 7);
  return flags.filter((flag) => flag.date >= month);
}

/**
 * The rules of the criteria version a vacancy was rated by, for its numbers, each with what the rater found for it in
 * the text. A number the version does not know reads as `Plus 7` and weighs 0. An old rating has no findings.
 */
function ratedRules(
  words: Catalog['shared'],
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): { plus: JudgedRule[]; minus: JudgedRule[] } {
  const rating = vacancy.rating;
  const rules = (
    known: readonly RuleText[] | undefined,
    numbers: readonly number[],
    findings: readonly Finding[] | undefined,
    word: (n: number) => string,
  ) =>
    numbers.map((n): JudgedRule => ({
      ...(known?.find((rule) => rule.n === n) ?? { n, text: word(n), weight: 0, label: null }),
      found: findings?.find((finding) => finding.n === n)?.words ?? null,
    }));
  return {
    plus: rules(version?.plus, rating?.plus ?? [], rating?.plusFound, words.score.plusN),
    minus: rules(version?.minus, rating?.minus ?? [], rating?.minusFound, words.score.minusN),
  };
}

/**
 * The label of a mark: the agent's own words of an `other` mark, the label of the hard rule in the criteria version,
 * or the key in words when the version does not have the rule.
 */
export function markLabel(mark: Mark, version: CriteriaVersion | null): string {
  if (mark.text) return mark.text;
  return version?.hardRules.find((rule) => rule.key === mark.key)?.label ?? keyLabel(mark.key);
}

/**
 * The badge of a mark: `? <rule>` or the agent's words, explained on hover by the rule's `unclear` text in the
 * criteria version (see `markHint`).
 */
export function markChip(
  words: Catalog['shared'],
  mark: Mark,
  version: CriteriaVersion | null,
): RuleChip {
  const rule = version?.hardRules.find((item) => item.key === mark.key);
  return {
    kind: 'mark',
    text: markLabel(mark, version),
    hint: markHint(words.marks, mark.key, rule?.unclear),
  };
}

/** The badge of a flag of the server: its label from the catalog, the key in words for a flag the catalog does not know. */
export function systemChip(words: Catalog['shared'], key: string): RuleChip {
  return {
    kind: 'system',
    text: systemFlagLabel(words.marks, key, keyLabel(key)),
    hint: words.marks.systemHint,
  };
}

/**
 * The pluses and minuses of a vacancy named by what the text shows, or by their rule when the rater found nothing;
 * the bubble quotes the rule of the criteria version it was rated by (see `ratedRules`). Then the agent's marks and
 * the server's system flags. Marks do not change the score.
 */
export function ratingChips(
  words: Catalog['shared'],
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): RuleChip[] {
  const { plus, minus } = ratedRules(words, vacancy, version);
  return [
    ...plus.map((rule): RuleChip => ({ kind: 'plus', ...judgedChip(rule) })),
    ...minus.map((rule): RuleChip => ({ kind: 'minus', ...judgedChip(rule), n: rule.n })),
    ...vacancy.marks.map((mark) => markChip(words, mark, version)),
    ...vacancy.flags.map((key) => systemChip(words, key)),
  ];
}

/** The text of a plus or minus chip and its bubble, which quotes the rule. */
function judgedChip(rule: JudgedRule): { text: string; hint: string } {
  return { text: chipText(rule, rule.found), hint: rule.text };
}

/**
 * The score of a rated vacancy and its parts with the weights of the version it was rated by
 * (`+2 Senior with ownership; −1 Commute = 1, 58/100`); `null` without a score. A number the version does not know weighs 0.
 */
export function ratingBreakdown(
  words: Catalog['shared'],
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): string | null {
  const rating = vacancy.rating;
  if (!rating || rating.score === null || rating.raw === null) return null;
  const { plus, minus } = ratedRules(words, vacancy, version);
  return scoreBreakdown(words.score, plus, minus, rating.raw, rating.score);
}

type VacancyWords = Catalog['vacancy'];

/** A move that says more than its status: back from a later status, or out of a merge. */
function changeWords(w: VacancyWords, change: StatusChange): string {
  const words = moveWords(w, change);
  const rules = change.rules;
  return change.to === 'filtered' && rules.length > 0
    ? `${words}: ${rules.map(keyLabel).join(', ')}`
    : words;
}

/** A move of the screening that the statuses alone do not tell; null for any other. */
function screeningWords(w: VacancyWords, change: StatusChange): string | null {
  const { from, to } = change;
  if (from === 'filtered' && to === 'discovered') return w.moves.backToLoad;
  if (to !== 'filtered') return null;
  if (from === 'passed') return w.moves.filteredAtRating;
  const byCard = from === 'discovered' && !change.rules.includes(COMPANY_BLOCKED);
  return byCard ? w.moves.filteredByCard : null;
}

function moveWords(w: VacancyWords, change: StatusChange): string {
  const { from, to } = change;
  if (from === 'merged') return w.moves.split;
  if (from === 'title_rejected') return w.moves.letThrough;
  if (to === 'fetched' && from !== null && from !== 'discovered') return w.moves.backInQueue;
  const screened = screeningWords(w, change);
  if (screened !== null) return screened;
  if (to === 'new' && from !== 'passed') return w.moves.returned;
  if (to === 'closed' && change.closedReason === 'unseen') return w.moves.closedUnseen;
  if (to === 'discovered' && from === 'closed') return w.moves.seenAgain;
  return (w.to as Readonly<Record<string, string>>)[to] ?? keyLabel(to);
}

/** The status changes of a vacancy for the timeline: what happened in words, and who did it. */
export function historyEvents(w: VacancyWords, history: readonly StatusChange[]): TimelineEvent[] {
  return history.map((change) => ({
    date: change.at,
    status: changeWords(w, change),
    text: w.by[change.by] ?? change.by,
  }));
}

/** The kind of a file of a preparation in words of the catalog; the key in words for a kind it does not know. */
export function fileKind(w: VacancyWords, kind: string): string {
  return w.fileKinds[kind] ?? keyLabel(kind);
}

/** What the user can do with a vacancy in its status. */
export interface StatusActions {
  readonly shortlist: boolean;
  readonly reject: boolean;
  readonly applied: boolean;
  /** Takes the user's decision back: the vacancy waits in Review again. */
  readonly backToReview: boolean;
  readonly returnToQueue: boolean;
}

/** `prepared`: the application was prepared, so a rejected vacancy cannot go back to Review. */
export function statusActions(status: string, prepared = false): StatusActions {
  return {
    shortlist: status === 'new',
    reject: ['new', 'shortlisted', 'preparing', 'prepared'].includes(status),
    applied: ['shortlisted', 'preparing', 'prepared'].includes(status),
    backToReview: status === 'shortlisted' || (status === 'rejected' && !prepared),
    returnToQueue: status === 'filtered',
  };
}

/** What a link to an earlier vacancy says, before the link to it. */
export function duplicateNote(w: VacancyWords, link: DuplicateLink): string {
  return w.duplicateNote[link.kind](`${Math.round(link.similarity * 100)}%`);
}
