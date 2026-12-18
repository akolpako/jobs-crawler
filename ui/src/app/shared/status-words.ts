import { COMPANY_BLOCKED, VacancyDetail, VacancyStatus } from '../api/vacancy';
import type { Catalog } from '../i18n/en';
import { keyLabel } from './key-label';
import { PillTone } from './pill/pill';

type SharedWords = Catalog['shared'];

const TONES: Readonly<Record<string, PillTone>> = {
  new: 'violet',
  shortlisted: 'violet',
  preparing: 'violet',
  prepared: 'ok',
  applied: 'ok',
  closed: 'warn',
  fetched: 'neutral',
  passed: 'violet',
};

/** A vacancy status in words of the catalog; the key in words for a status the catalog does not know. */
export function statusWord(words: SharedWords, status: string): string {
  return (words.status as Readonly<Record<string, string>>)[status] ?? keyLabel(status);
}

/** A vacancy status as a pill, such as `Shortlisted` in violet. */
export function statusPill(words: SharedWords, status: string): { text: string; tone: PillTone } {
  return { text: statusWord(words, status), tone: TONES[status] ?? 'neutral' };
}

/** Whether a run of the built-in evaluation, not the agent, moved the vacancy to `status` last. */
export function byBuiltIn(vacancy: Pick<VacancyDetail, 'history'>, status: VacancyStatus): boolean {
  return [...vacancy.history].reverse().find((change) => change.to === status)?.by === 'built_in';
}

/** Whether the check of the card filtered the vacancy out, before its text was downloaded. */
export function filteredByCard(filter: VacancyDetail['filter']): boolean {
  return filter?.verdict === 'reject' && filter.step === 'card';
}

/**
 * Who filtered the vacancy out: the user's block of the company, the check of the card, or the agent or a built-in run
 * at one of the two steps.
 */
export function decidedBy(
  words: SharedWords,
  filter: VacancyDetail['filter'],
  builtIn = false,
): string {
  if (filter?.rules.some((rule) => rule.criterion === COMPANY_BLOCKED)) {
    return words.filter.companyBlocked;
  }
  const w = words.filter;
  if (filter?.step === 'card') return w.byCard;
  if (builtIn) return filter?.step === 'rating' ? w.byBuiltInAtRating : w.byBuiltInAtFilter;
  return filter?.step === 'rating' ? w.byAgentAtRating : w.byAgentAtFilter;
}

/**
 * The caption of a filter quote: the rule it shows and the step that found it, `Language · filter step`. A `step` of
 * `null` leaves the step out, `Language`, where the facts next to the quote already name it.
 */
export function quoteCite(
  words: SharedWords,
  criterion: string,
  step: 'card' | 'filter' | 'rating' | undefined | null,
): string {
  if (step === null || step === 'card') return keyLabel(criterion);
  return `${keyLabel(criterion)} · ${step === 'rating' ? words.filter.ratingStep : words.filter.filterStep}`;
}

/** The rules of a filtered vacancy as one badge: both names up to two, `Contract, Language`, else `Contract +2`. */
export function rulesBadge(words: SharedWords, rules: readonly string[]): string {
  return namesBadge(words, rules.map(keyLabel));
}

/** As `rulesBadge`, for names that are shown as written, such as what was found in a vacancy. */
export function namesBadge(words: SharedWords, names: readonly string[]): string {
  if (names.length === 0) return words.filter.unknownRule;
  if (names.length <= 2) return names.join(', ');
  return `${names[0]} +${names.length - 1}`;
}

/** The quotes of the rules a vacancy was filtered out by, to show and mark; none unless it was rejected. */
export function filterQuotes(
  filter: VacancyDetail['filter'],
): { readonly criterion: string; readonly quote: string }[] {
  if (filter?.verdict !== 'reject') return [];
  return filter.rules.flatMap((rule) =>
    rule.quote ? [{ criterion: rule.criterion, quote: rule.quote }] : [],
  );
}
