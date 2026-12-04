import { CriteriaVersion, Mark, RuleText } from '../api/criteria';
import { keyLabel } from '../shared/key-label';
import type { Catalog } from '../i18n/en';
import { markHint } from '../shared/mark-words';
import { RedFlagFact } from '../api/company';
import { DuplicateLink, StatusChange, VacancyDetail, VacancyStatus } from '../api/vacancy';
import { scoreBreakdown } from '../shared/score/score';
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
 * The rules of the criteria version a vacancy was rated by, for its numbers. A number the version does not know reads
 * as `Plus 7` and weighs 0.
 */
function ratedRules(
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): { plus: RuleText[]; minus: RuleText[] } {
  const rating = vacancy.rating;
  const rules = (
    known: readonly RuleText[] | undefined,
    numbers: readonly number[],
    word: string,
  ) =>
    numbers.map(
      (n): RuleText =>
        known?.find((rule) => rule.n === n) ?? { n, text: `${word} ${n}`, weight: 0, label: null },
    );
  return {
    plus: rules(version?.plus, rating?.plus ?? [], 'Plus'),
    minus: rules(version?.minus, rating?.minus ?? [], 'Minus'),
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

/** The badge of a flag of the server. */
export function systemChip(words: Catalog['shared'], key: string): RuleChip {
  return { kind: 'system', text: keyLabel(key), hint: words.marks.systemHint };
}

/**
 * The pluses and minuses of a vacancy as the texts of the criteria version it was rated by (see `ratedRules`), then
 * the agent's marks and the server's system flags. Marks do not change the score.
 */
export function ratingChips(
  words: Catalog['shared'],
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): RuleChip[] {
  const { plus, minus } = ratedRules(vacancy, version);
  return [
    ...plus.map((rule): RuleChip => ({ kind: 'plus', text: rule.text })),
    ...minus.map((rule): RuleChip => ({ kind: 'minus', text: rule.text, n: rule.n })),
    ...vacancy.marks.map((mark) => markChip(words, mark, version)),
    ...vacancy.flags.map((key) => systemChip(words, key)),
  ];
}

/**
 * The score of a rated vacancy and its parts with the weights of the version it was rated by
 * (`+2 Role scope, −1 Commute = 1, 58/100`); `null` without a score. A number the version does not know weighs 0.
 */
export function ratingBreakdown(
  words: Catalog['shared'],
  vacancy: VacancyDetail,
  version: CriteriaVersion | null,
): string | null {
  const rating = vacancy.rating;
  if (!rating || rating.score === null || rating.raw === null) return null;
  const { plus, minus } = ratedRules(vacancy, version);
  return scoreBreakdown(words.score, plus, minus, rating.raw, rating.score);
}

const BY: Readonly<Record<string, string>> = { user: 'you', agent: 'agent', system: 'system' };

/** What a move to a status says, whatever it came from. */
const TO: Readonly<Record<VacancyStatus, string>> = {
  discovered: 'Found',
  title_rejected: 'Dropped by the title filter',
  fetched: 'Text downloaded',
  passed: 'Passed the filter',
  filtered: 'Filtered out',
  new: 'Rated',
  shortlisted: 'Shortlisted',
  rejected: 'Rejected',
  preparing: 'Preparation started',
  prepared: 'Application prepared',
  applied: 'Applied',
  closed: 'Taken down by the employer',
  merged: 'Merged into an earlier posting',
};

/** A move that says more than its status: back from a later status, or out of a merge. */
function changeWords(change: StatusChange): string {
  const words = moveWords(change);
  const rules = change.rules;
  return change.to === 'filtered' && rules.length > 0
    ? `${words}: ${rules.map(keyLabel).join(', ')}`
    : words;
}

function moveWords(change: StatusChange): string {
  const { from, to } = change;
  if (from === 'merged') return 'Split from the posting it was merged into';
  if (from === 'title_rejected') return 'Let through by the title filter';
  if (to === 'fetched' && from !== null && from !== 'discovered') {
    return 'Back in the queue of the filters';
  }
  if (to === 'filtered' && from === 'passed') return 'Filtered out at the rating step';
  if (to === 'new' && from !== 'passed') return 'Returned to Review';
  return TO[to];
}

/** The status changes of a vacancy for the timeline: what happened in words, and who did it. */
export function historyEvents(history: readonly StatusChange[]): TimelineEvent[] {
  return history.map((change) => ({
    date: change.at,
    status: changeWords(change),
    text: BY[change.by] ?? change.by,
  }));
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
export function duplicateNote(link: DuplicateLink): string {
  const alike = `texts ${Math.round(link.similarity * 100)}% alike`;
  switch (link.kind) {
    case 'doubtful':
      return `Maybe the same vacancy on another site, ${alike}, too different to merge on their own:`;
    case 'parallel':
      return `The same title posted twice at once, so probably a second hire, ${alike}:`;
    case 'reposted':
      return `Posted again after the earlier one went, ${alike}:`;
  }
}
