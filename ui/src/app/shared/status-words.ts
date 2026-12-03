import { COMPANY_BLOCKED, VacancyDetail } from '../api/vacancy';
import { keyLabel } from './key-label';
import { PillTone } from './pill/pill';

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

/** A vacancy status as a pill, such as `Shortlisted` in violet. */
export function statusPill(status: string): { text: string; tone: PillTone } {
  return { text: keyLabel(status), tone: TONES[status] ?? 'neutral' };
}

/** Who filtered the vacancy out: the user's block of the company, or the agent at one of its two steps. */
export function decidedBy(filter: VacancyDetail['filter']): string {
  if (filter?.rules.some((rule) => rule.criterion === COMPANY_BLOCKED)) {
    return 'server, company blocked';
  }
  return filter?.step === 'rating' ? 'agent, rating step' : 'agent, filter step';
}

/** The caption of a filter quote: the rule it shows and the step that found it, `Language · filter step`. */
export function quoteCite(criterion: string, step: 'filter' | 'rating' | undefined): string {
  return `${keyLabel(criterion)} · ${step === 'rating' ? 'rating step' : 'filter step'}`;
}

/** The rules of a filtered vacancy as one badge: both names up to two, `Contract, Language`, else `Contract +2`. */
export function rulesBadge(rules: readonly string[]): string {
  if (rules.length === 0) return keyLabel('unknown');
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
