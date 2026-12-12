import { RuleText } from '../../api/criteria';
import { RedFlagFact } from '../../api/company';

/**
 * The labels Onboarding gives the minus of the company red flag, in each language it may have been written in, and the German word of earlier versions. The
 * criteria carry no other mark of that minus, and the user may change the language after Onboarding.
 */
export const RED_FLAG_LABELS: readonly string[] = [
  'Company red flag',
  'Красный флаг компании',
  'Warnsignal der Firma',
  'Warnzeichen der Firma',
];

/**
 * The bubble of a minus: the red flags of the company for the minus of the company red flag (`Company red flag: Cut
 * 60 jobs.`), the rule as the user wrote it for any other minus or a company without a red flag.
 */
export function minusHint(rule: RuleText, flags: readonly RedFlagFact[], redFlag: string): string {
  if (flags.length === 0 || rule.label === null || !RED_FLAG_LABELS.includes(rule.label)) {
    return rule.text;
  }
  return `${redFlag}: ${flags.map((flag) => flag.fact).join(' ')}`;
}
