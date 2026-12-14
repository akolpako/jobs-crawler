import { HardRule, RuleText } from '../api/criteria';
import { RuleChange, RuleProposal, RuleValue } from '../api/proposal';
import type { Catalog } from '../i18n/en';

/** The texts of the Proposals page in the language of the interface. */
export type ProposalWords = Catalog['settings']['proposals']['words'];

const TITLE_LISTS = ['title_pass', 'title_fail', 'title_override'] as const;
type TitleList = (typeof TITLE_LISTS)[number];
const RULE_KINDS = ['hard_rule', 'plus', 'minus'] as const;
type RuleKind = (typeof RULE_KINDS)[number];
const SOURCES = ['reject_reasons', 'other_marks', 'title_audit'] as const;
type Source = (typeof SOURCES)[number];

function isOneOf<T extends string>(list: readonly T[], value: string): value is T {
  return (list as readonly string[]).includes(value);
}

export function isTitleChange(change: RuleChange): boolean {
  return isOneOf<TitleList>(TITLE_LISTS, change.target);
}

/** The name of the list of a title word, such as "pass words". */
export function titleList(w: ProposalWords, change: RuleChange): string {
  return isOneOf<TitleList>(TITLE_LISTS, change.target) ? w.lists[change.target] : change.target;
}

/** "hard rule", "plus", "minus", or "rule" for a title word. */
export function ruleKind(w: ProposalWords, change: RuleChange): string {
  return isOneOf<RuleKind>(RULE_KINDS, change.target) ? w.kinds[change.target] : w.kinds.rule;
}

/** The unit of `evidenceCount`: "rejected", "marks" or "titles". */
export function evidenceUnit(w: ProposalWords, source: string): string {
  return isOneOf<Source>(SOURCES, source) ? w.units[source] : '';
}

/** "From the title audit". */
export function sourceWords(w: ProposalWords, source: string): string {
  return isOneOf<Source>(SOURCES, source) ? w.from[source] : source;
}

function asRule(value: RuleValue | null): (HardRule & RuleText) | null {
  return typeof value === 'object' && value !== null ? (value as HardRule & RuleText) : null;
}

function word(value: RuleValue | null): string {
  return typeof value === 'string' ? value : '';
}

/** "Remove “fullstack” from the pass words", "Change the hard rule Language", "Add the minus Commute". */
export function headline(w: ProposalWords, change: RuleChange): string {
  if (isTitleChange(change)) {
    return change.op === 'add'
      ? w.addWord(word(change.after), titleList(w, change))
      : w.removeWord(word(change.before), titleList(w, change));
  }
  const rule = asRule(change.after) ?? asRule(change.before);
  const name = rule?.label || rule?.text || change.key || '';
  return w.ruleHeadline(change.op, ruleKind(w, change), name);
}

/** A field of a rule as the proposal shows it. */
export interface RuleField {
  readonly name: string;
  readonly before: string;
  readonly after: string;
}

type FieldKey = keyof ProposalWords['fields'];

const FIELDS: Record<string, readonly (readonly [keyof (HardRule & RuleText), FieldKey])[]> = {
  hard_rule: [
    ['label', 'name'],
    ['fail', 'fail'],
    ['unclear', 'unclear'],
    ['pass', 'pass'],
  ],
  plus: [
    ['label', 'label'],
    ['text', 'text'],
    ['weight', 'weight'],
  ],
  minus: [
    ['label', 'label'],
    ['text', 'text'],
    ['weight', 'weight'],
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
export function ruleFields(w: ProposalWords, change: RuleChange): RuleField[] {
  const before = asRule(change.before);
  const after = asRule(change.after);
  return (FIELDS[change.target] ?? [])
    .map(([field, name]) => ({
      name: w.fields[name],
      before: shown(before?.[field], field === 'weight'),
      after: shown(after?.[field], field === 'weight'),
    }))
    .filter((field) =>
      change.op === 'update' ? field.before !== field.after : field.before || field.after,
    );
}

/** How many fields of the rule an update leaves as they are. */
export function fieldsKept(change: RuleChange): number {
  return change.op === 'update' ? (FIELDS[change.target]?.length ?? 0) - changedFields(change) : 0;
}

/** A change of the criteria that only a weight or a label makes: the server scores again, nothing goes back. */
export function onlyWeightsOrLabels(change: RuleChange): boolean {
  return (
    change.op === 'update' &&
    !isTitleChange(change) &&
    (FIELDS[change.target] ?? []).every(
      ([field]) =>
        field === 'weight' ||
        field === 'label' ||
        shown(asRule(change.before)?.[field], false) ===
          shown(asRule(change.after)?.[field], false),
    )
  );
}

function changedFields(change: RuleChange): number {
  const before = asRule(change.before);
  const after = asRule(change.after);
  return (FIELDS[change.target] ?? []).filter(
    ([field]) =>
      shown(before?.[field], field === 'weight') !== shown(after?.[field], field === 'weight'),
  ).length;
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
export function answeredWhere(w: ProposalWords, proposal: RuleProposal): string {
  return proposal.decidedVia === 'chat' ? w.inChat : w.here;
}

/** A piece of the short change of a field: kept, taken out or put in. */
export interface HunkPart {
  readonly text: string;
  readonly kind: 'same' | 'del' | 'ins';
}

/**
 * The change of one field as the words that change: what both texts share at the start and the end stays plain, the
 * middle is taken out and put in. A long shared part keeps `keep` words next to the change and an ellipsis for the rest.
 */
export function changeHunks(before: string, after: string, keep = 4): HunkPart[] {
  const cut = (text: string) => text.split(/(\s+|[,.;:])/).filter((part) => part !== '');
  const a = cut(before);
  const b = cut(after);
  let start = 0;
  while (start < a.length && start < b.length && a[start] === b[start]) start++;
  let end = 0;
  while (
    end < a.length - start &&
    end < b.length - start &&
    a[a.length - 1 - end] === b[b.length - 1 - end]
  ) {
    end++;
  }
  const head = a.slice(0, start).join('');
  const tail = a.slice(a.length - end).join('');
  const words = (text: string) => text.trim().split(/\s+/).filter(Boolean);
  const lead =
    words(head).length > keep
      ? `… ${words(head).slice(-keep).join(' ')}${/\s$/.test(head) ? ' ' : ''}`
      : head;
  const rest =
    words(tail).length > keep
      ? `${/^\s/.test(tail) ? ' ' : ''}${words(tail).slice(0, keep).join(' ')} …`
      : tail;
  const parts: HunkPart[] = [
    { text: lead, kind: 'same' },
    { text: a.slice(start, a.length - end).join(''), kind: 'del' },
    { text: b.slice(start, b.length - end).join(''), kind: 'ins' },
    { text: rest, kind: 'same' },
  ];
  return parts.filter((part) => part.text !== '');
}
