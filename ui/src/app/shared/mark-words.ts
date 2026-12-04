import { OTHER_MARK } from '../api/criteria';
import type { Catalog } from '../i18n/en';

type MarkWords = Catalog['shared']['marks'];

/**
 * What the badge of a mark says on hover and focus: the rule's `unclear` text, or that an `other` mark is the agent's
 * own words.
 *
 * @param unclear the `unclear` text of the rule in the criteria the vacancy was evaluated by; `null` or absent when
 *                they do not have the rule
 */
export function markHint(
  words: MarkWords,
  key: string,
  unclear: string | null | undefined,
): string {
  if (key === OTHER_MARK) return words.otherHint;
  return unclear ?? words.goneRuleHint;
}

/** A flag of the server in words of the catalog; the server's label for a flag the catalog does not know. */
export function systemFlagLabel(words: MarkWords, key: string, label: string): string {
  return words.system[key] ?? label;
}

/** The label the server gives the reason `other` when the user wrote no words of their own (`RejectReason.other()`); not translated there. */
const SERVER_OTHER_LABEL = 'Other';

/**
 * A reason to turn a vacancy down: `other` in words of the catalog unless the user wrote their own, the others as the
 * criteria name them.
 */
export function reasonLabel(
  words: MarkWords,
  reason: { readonly key: string; readonly label: string },
): string {
  return reason.key === OTHER_MARK && reason.label === SERVER_OTHER_LABEL
    ? words.other
    : reason.label;
}
