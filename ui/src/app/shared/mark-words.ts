import { OTHER_MARK } from '../api/criteria';

/** What the badge of an `other` mark says on hover: its text is not a rule of the criteria. */
export const OTHER_MARK_HINT = "The agent's own words: no hard rule fit.";

/** What the badge of a server flag says on hover. */
export const SYSTEM_FLAG_HINT = 'Set by the server; it does not change the score.';

/** What the badge of a mark says when the criteria it was made with no longer have its rule. */
export const GONE_RULE_HINT = 'The criteria of this evaluation no longer have this rule.';

/**
 * What the badge of a mark says on hover and focus: the rule's `unclear` text, or that an `other` mark is the agent's
 * own words.
 *
 * @param unclear the `unclear` text of the rule in the criteria the vacancy was evaluated by; `null` or absent when
 *                they do not have the rule
 */
export function markHint(key: string, unclear: string | null | undefined): string {
  if (key === OTHER_MARK) return OTHER_MARK_HINT;
  return unclear ?? GONE_RULE_HINT;
}
