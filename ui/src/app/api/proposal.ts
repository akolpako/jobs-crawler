import { HardRule, RuleText } from './criteria';
import { Narrows, Schemas } from './schemas';

/** What a proposal changes: the criteria (`hard_rule`, `plus`, `minus`) or the title filter. */
export type RuleTarget = Schemas['RuleTarget'];

/**
 * A rule as its list keeps it: a title word as a string, a hard rule, plus or minus as an object. A hard rule the
 * proposal adds has no key yet.
 */
export type RuleValue =
  | string
  | (Omit<HardRule, 'key'> & { readonly key: string | null })
  | RuleText;

/**
 * One change of one rule, structured so that an accepted one is applied as it is. The description leaves `before`
 * and `after` open (`null` for an add or a remove); the UI reads them as rules.
 */
export type RuleChange = Narrows<
  Omit<Schemas['ProposalChangeBody'], 'before' | 'after'> & {
    readonly before: RuleValue | null;
    readonly after: RuleValue | null;
  },
  Schemas['ProposalChangeBody']
>;

export type ProposalStatus = Schemas['ProposalStatus'];

/** The agent's proposal to change a rule, and the user's answer (`GET /api/rule-proposals`). */
export type RuleProposal = Narrows<
  Omit<Schemas['RuleProposalResponse'], 'change'> & { readonly change: RuleChange },
  Schemas['RuleProposalResponse']
>;

/** The user's answer: a rejection needs the reason. */
export type ProposalAnswer = Schemas['DecisionRequest'];
