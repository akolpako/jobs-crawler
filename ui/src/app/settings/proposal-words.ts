import { HardRule, RuleText } from '../api/criteria';
import { RuleChange, RuleProposal, RuleValue } from '../api/proposal';

const TITLE_LISTS: Record<string, string> = {
  title_pass: 'pass words',
  title_fail: 'fail words',
  title_override: 'overrides',
};
const RULE_KINDS: Record<string, string> = { hard_rule: 'hard rule', plus: 'plus', minus: 'minus' };
const UNITS: Record<string, string> = {
  reject_reasons: 'rejected',
  other_marks: 'marks',
  title_audit: 'titles',
};
const FROM: Record<string, string> = {
  reject_reasons: 'From your reject reasons',
  other_marks: "From the agent's Other marks",
  title_audit: 'From the title audit',
};

const DAY_TIME = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

/** "25 Nov, 23:26". */
export function dayAndTime(at: string): string {
  return DAY_TIME.format(new Date(at));
}

export function isTitleChange(change: RuleChange): boolean {
  return change.target in TITLE_LISTS;
}

/** The name of the list of a title word, such as "pass words". */
export function titleList(change: RuleChange): string {
  return TITLE_LISTS[change.target] ?? change.target;
}

/** "hard rule", "plus", "minus", or "rule" for a title word. */
export function ruleKind(change: RuleChange): string {
  return RULE_KINDS[change.target] ?? 'rule';
}

/** The unit of `evidenceCount`: "rejected", "marks" or "titles". */
export function evidenceUnit(source: string): string {
  return UNITS[source] ?? '';
}

/** "From the title audit". */
export function sourceWords(source: string): string {
  return FROM[source] ?? source;
}

function asRule(value: RuleValue | null): (HardRule & RuleText) | null {
  return typeof value === 'object' && value !== null ? (value as HardRule & RuleText) : null;
}

function word(value: RuleValue | null): string {
  return typeof value === 'string' ? value : '';
}

/** "Remove “fullstack” from the pass words", "Change the hard rule Language", "Add the minus Commute". */
export function headline(change: RuleChange): string {
  if (isTitleChange(change)) {
    return change.op === 'add'
      ? `Add “${word(change.after)}” to the ${titleList(change)}`
      : `Remove “${word(change.before)}” from the ${titleList(change)}`;
  }
  const rule = asRule(change.after) ?? asRule(change.before);
  const what = `the ${ruleKind(change)} ${rule?.label || rule?.text || change.key || ''}`.trim();
  if (change.op === 'add') return `Add ${what}`;
  return change.op === 'remove' ? `Remove ${what}` : `Change ${what}`;
}

/** A field of a rule as the proposal shows it. */
export interface RuleField {
  readonly name: string;
  readonly before: string;
  readonly after: string;
}

const FIELDS: Record<string, readonly (readonly [keyof (HardRule & RuleText), string])[]> = {
  hard_rule: [
    ['label', 'Name'],
    ['fail', 'Rejects when'],
    ['unclear', 'Marks when'],
    ['pass', 'Passes'],
  ],
  plus: [
    ['label', 'Label'],
    ['text', 'Text'],
    ['weight', 'Weight'],
  ],
  minus: [
    ['label', 'Label'],
    ['text', 'Text'],
    ['weight', 'Weight'],
  ],
};

function shown(value: unknown, weight: boolean): string {
  if (value === null || value === undefined || value === '') return '';
  if (weight && typeof value === 'number')
    return value > 0 ? `+${value}` : value < 0 ? `−${-value}` : '0';
  return String(value);
}

/**
 * The fields of a rule change with their text now and as proposed: of an update only those that change, of an add
 * or a remove those the rule has.
 */
export function ruleFields(change: RuleChange): RuleField[] {
  const before = asRule(change.before);
  const after = asRule(change.after);
  return (FIELDS[change.target] ?? [])
    .map(([field, name]) => ({
      name,
      before: shown(before?.[field], field === 'weight'),
      after: shown(after?.[field], field === 'weight'),
    }))
    .filter((field) =>
      change.op === 'update' ? field.before !== field.after : field.before || field.after,
    );
}

/** How many fields of the rule an update leaves as they are. */
export function fieldsKept(change: RuleChange): number {
  return change.op === 'update'
    ? (FIELDS[change.target]?.length ?? 0) - ruleFields(change).length
    : 0;
}

/** A change of the criteria that only a weight or a label makes: the server scores again, nothing goes back. */
export function onlyWeightsOrLabels(change: RuleChange): boolean {
  return (
    change.op === 'update' &&
    !isTitleChange(change) &&
    ruleFields(change).every(
      (field) => field.name === 'Weight' || field.name === 'Label' || field.name === 'Name',
    )
  );
}

/** A part of a text: shared with the other side, or only on this one. */
export interface DiffPart {
  readonly text: string;
  readonly changed: boolean;
}

/**
 * `mine` cut into the words it shares with `other` and those only it has (the longest common run of words and
 * punctuation), so the change of a long rule shows where it is.
 */
export function wordDiff(mine: string, other: string): DiffPart[] {
  const cut = (text: string) => text.split(/(\s+|[,.;:])/).filter((part) => part !== '');
  const a = cut(mine);
  const b = cut(other);
  const common = Array.from({ length: a.length + 1 }, () =>
    new Array<number>(b.length + 1).fill(0),
  );
  for (let i = a.length - 1; i >= 0; i--) {
    for (let j = b.length - 1; j >= 0; j--) {
      common[i][j] =
        a[i] === b[j] ? common[i + 1][j + 1] + 1 : Math.max(common[i + 1][j], common[i][j + 1]);
    }
  }
  const parts: DiffPart[] = [];
  const push = (text: string, changed: boolean) => {
    const last = parts.at(-1);
    if (last && last.changed === changed)
      parts[parts.length - 1] = { text: last.text + text, changed };
    else parts.push({ text, changed });
  };
  let i = 0;
  let j = 0;
  while (i < a.length) {
    if (j < b.length && a[i] === b[j]) {
      push(a[i++], false);
      j++;
    } else if (j < b.length && common[i][j + 1] >= common[i + 1][j]) {
      j++;
    } else {
      push(a[i++], true);
    }
  }
  return parts;
}

/** "Accepted in the chat on 24 Nov, 22:47": where and when a proposal was answered. */
export function answeredWhere(proposal: RuleProposal): string {
  return proposal.decidedVia === 'chat' ? 'in the chat' : 'here';
}
