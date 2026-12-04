import { COMPANY_BLOCKED, VacancyDetail } from '../api/vacancy';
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

/** Who filtered the vacancy out: the user's block of the company, or the agent at one of its two steps. */
export function decidedBy(words: SharedWords, filter: VacancyDetail['filter']): string {
  if (filter?.rules.some((rule) => rule.criterion === COMPANY_BLOCKED)) {
    return words.filter.companyBlocked;
  }
  return filter?.step === 'rating' ? words.filter.byAgentAtRating : words.filter.byAgentAtFilter;
}

/** The caption of a filter quote: the rule it shows and the step that found it, `Language · filter step`. */
export function quoteCite(
  words: SharedWords,
  criterion: string,
  step: 'filter' | 'rating' | undefined,
): string {
  return `${keyLabel(criterion)} · ${step === 'rating' ? words.filter.ratingStep : words.filter.filterStep}`;
}

/** The rules of a filtered vacancy as one badge: both names up to two, `Contract, Language`, else `Contract +2`. */
export function rulesBadge(words: SharedWords, rules: readonly string[]): string {
  if (rules.length === 0) return words.filter.unknownRule;
  if (rules.length <= 2) return rules.map(keyLabel).join(', ');
  return `${keyLabel(rules[0])} +${rules.length - 1}`;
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
