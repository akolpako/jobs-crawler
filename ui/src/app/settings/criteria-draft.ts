import { CriteriaBody, CriteriaVersion } from '../api/criteria';
import { ruleName } from '../shared/score/score';

/** A hard rule as its fields edit it. `key` is empty for a rule not saved yet: the server makes it of the label. */
export interface HardRuleFields {
  key: string;
  label: string;
  /** Empty when the rule never rejects. */
  fail: string;
  /** Empty when the rule never marks. */
  unclear: string;
  /** Empty when the rule does not say what passes. */
  pass: string;
  /** ISO codes of the countries the rule allows; empty when it checks no country. */
  countries: readonly string[];
}

/** A plus or a minus as its fields edit it. `label` is empty when the rule has none. */
export interface WeightedFields {
  n: number;
  text: string;
  weight: number;
  label: string;
}

/**
 * An item of the draft: its fields now, the fields of the saved item it came from (`null` for a new one) and whether
 * it is removed. A removed item stays in the draft, struck through, until the save or Undo.
 */
export interface DraftItem<T> {
  readonly id: number;
  readonly value: T;
  readonly orig: T | null;
  readonly removed: boolean;
}

export type ListKey = 'hardRules' | 'plus' | 'minus';

/** The criteria as the page edits them, item by item, against the active version. */
export interface CriteriaDraft {
  readonly hardRules: readonly DraftItem<HardRuleFields>[];
  readonly plus: readonly DraftItem<WeightedFields>[];
  readonly minus: readonly DraftItem<WeightedFields>[];
  readonly notes: string;
  /** The notes of the active version. */
  readonly savedNotes: string;
}

export type ItemState = '' | 'changed' | 'new' | 'removed';

export interface Changes {
  readonly changed: number;
  readonly added: number;
  readonly removed: number;
}

/** All changes of a draft together. */
export function totalOf(changes: Changes): number {
  return changes.changed + changes.added + changes.removed;
}

let lastId = 0;

/** A new id for an item of a draft, unique in the page. */
export function newId(): number {
  return ++lastId;
}

function hardRuleFields(rule: CriteriaVersion['hardRules'][number]): HardRuleFields {
  return {
    key: rule.key ?? '',
    label: rule.label,
    fail: rule.fail ?? '',
    unclear: rule.unclear ?? '',
    pass: rule.pass ?? '',
    countries: rule.countries,
  };
}

function weightedFields(rule: CriteriaVersion['plus'][number]): WeightedFields {
  return { n: rule.n, text: rule.text, weight: rule.weight, label: rule.label ?? '' };
}

/**
 * Items of `from` compared with those of `saved` by `id`: an item of `from` takes the saved one with the same id as its
 * original, a saved item missing in `from` comes last, removed.
 */
function compared<T>(
  from: readonly T[],
  saved: readonly T[],
  idOf: (item: T) => string,
): DraftItem<T>[] {
  const savedById = new Map(saved.map((item) => [idOf(item), item]));
  const ids = new Set(from.map(idOf));
  return [
    ...from.map((value) => ({
      id: newId(),
      value,
      orig: savedById.get(idOf(value)) ?? null,
      removed: false,
    })),
    ...saved
      .filter((item) => !ids.has(idOf(item)))
      .map((orig) => ({ id: newId(), value: orig, orig, removed: true })),
  ];
}

/**
 * The draft of `from` against the active version `saved`: the active version itself when `from` is it, an older one
 * with its differences from the active one marked otherwise. Hard rules are matched by key, pluses and minuses by
 * number.
 */
export function toDraft(
  from: CriteriaVersion | null,
  saved: CriteriaVersion | null = from,
): CriteriaDraft {
  const rulesOf = (version: CriteriaVersion | null) => version?.hardRules.map(hardRuleFields) ?? [];
  const list = (version: CriteriaVersion | null, side: 'plus' | 'minus') =>
    version?.[side].map(weightedFields) ?? [];
  return {
    hardRules: compared(rulesOf(from), rulesOf(saved), (rule) => rule.key),
    plus: compared(list(from, 'plus'), list(saved, 'plus'), (rule) => String(rule.n)),
    minus: compared(list(from, 'minus'), list(saved, 'minus'), (rule) => String(rule.n)),
    notes: from?.notes ?? '',
    savedNotes: saved?.notes ?? '',
  };
}

const orNull = (text: string) => text.trim() || null;

function hardRuleBody(rule: HardRuleFields): CriteriaBody['hardRules'][number] {
  return {
    key: orNull(rule.key),
    label: rule.label.trim(),
    fail: orNull(rule.fail),
    unclear: orNull(rule.unclear),
    pass: orNull(rule.pass),
    countries: orNull(rule.fail) === null ? [] : rule.countries,
  };
}

function weightedBody(rule: WeightedFields): CriteriaBody['plus'][number] {
  return {
    n: Number(rule.n),
    text: rule.text.trim(),
    weight: Number(rule.weight),
    label: orNull(rule.label),
  };
}

/** The body of a save: the items not removed. The server checks what is missing or wrong and says so. */
export function toBody(draft: CriteriaDraft): CriteriaBody {
  const kept = <T>(items: readonly DraftItem<T>[]) =>
    items.filter((item) => !item.removed).map((item) => item.value);
  return {
    hardRules: kept(draft.hardRules).map(hardRuleBody),
    plus: kept(draft.plus).map(weightedBody),
    minus: kept(draft.minus).map(weightedBody),
    notes: draft.notes,
  };
}

function same<T>(list: ListKey, a: T, b: T): boolean {
  const body = (value: T) =>
    list === 'hardRules'
      ? hardRuleBody(value as HardRuleFields)
      : weightedBody(value as WeightedFields);
  return JSON.stringify(body(a)) === JSON.stringify(body(b));
}

/** Whether an item is changed, new or removed in the draft; empty when it is as saved. */
export function stateOf<T>(list: ListKey, item: DraftItem<T>): ItemState {
  if (item.removed) return 'removed';
  if (item.orig === null) return 'new';
  return same(list, item.value, item.orig) ? '' : 'changed';
}

/** How many items the draft changes, adds and removes; changed notes count as one change. */
export function changesOf(draft: CriteriaDraft): Changes {
  let changed = draft.notes === draft.savedNotes ? 0 : 1;
  let added = 0;
  let removed = 0;
  for (const list of ['hardRules', 'plus', 'minus'] as const) {
    for (const item of draft[list] as readonly DraftItem<unknown>[]) {
      const state = stateOf(list, item);
      if (state === 'changed') changed++;
      else if (state === 'new') added++;
      else if (state === 'removed') removed++;
    }
  }
  return { changed, added, removed };
}

/** The highest number of a plus and of a minus in any version. */
export interface UsedNumbers {
  readonly plus: number;
  readonly minus: number;
}

/**
 * `draft`, typed against an older active version, put on top of `now`: what the user changed, added or removed stays,
 * everything else is as stored. A changed item that is gone from `now` comes back as a new one, so its text is not
 * lost. A new plus or minus whose number another save gave out meanwhile takes the next free one.
 *
 * @param before the highest numbers of the versions the draft was typed against
 * @param used the highest numbers of the versions stored now
 */
export function rebaseCriteria(
  draft: CriteriaDraft,
  now: CriteriaVersion,
  before: UsedNumbers,
  used: UsedNumbers,
): CriteriaDraft {
  const stored = toDraft(now);
  const side = (list: 'plus' | 'minus') =>
    renumbered(
      rebaseItems(list, draft[list], stored[list], (rule) => String(rule.n)),
      draft[list],
      before[list],
      used[list],
    );
  return {
    hardRules: rebaseItems('hardRules', draft.hardRules, stored.hardRules, (rule) => rule.key),
    plus: side('plus'),
    minus: side('minus'),
    notes: draft.notes === draft.savedNotes ? stored.notes : draft.notes,
    savedNotes: stored.savedNotes,
  };
}

/** `item` with the country `code` allowed or no longer so; the saved countries keep their saved order. */
export function withCountryToggled(
  item: DraftItem<HardRuleFields>,
  code: string,
): DraftItem<HardRuleFields> {
  const now = item.value.countries;
  const next = now.includes(code) ? now.filter((other) => other !== code) : [...now, code];
  const saved = item.orig?.countries ?? [];
  const asSaved = saved.length === next.length && saved.every((other) => next.includes(other));
  return { ...item, value: { ...item.value, countries: asSaved ? saved : next } };
}

/** The user's item on top of the stored one: a field left alone takes the stored value. */
function onTop<T extends object>(mine: DraftItem<T>, was: T, now: T): DraftItem<T> {
  const value = { ...now };
  for (const field of Object.keys(mine.value) as (keyof T)[]) {
    if (JSON.stringify(mine.value[field]) !== JSON.stringify(was[field])) {
      value[field] = mine.value[field];
    }
  }
  return { id: mine.id, value, orig: now, removed: mine.removed };
}

function rebaseItems<T extends object>(
  list: ListKey,
  mine: readonly DraftItem<T>[],
  stored: readonly DraftItem<T>[],
  idOf: (item: T) => string,
): DraftItem<T>[] {
  const saved = new Map<string, { item: DraftItem<T>; was: T }>();
  for (const item of mine) {
    if (item.orig !== null) saved.set(idOf(item.orig), { item, was: item.orig });
  }
  const storedIds = new Set(stored.map((item) => idOf(item.value)));
  const merged = stored.map((item) => {
    const own = saved.get(idOf(item.value));
    return own ? onTop(own.item, own.was, item.value) : item;
  });
  const gone = mine
    .filter((item) => item.orig !== null && !storedIds.has(idOf(item.orig)))
    .filter((item) => stateOf(list, item) === 'changed')
    .map((item) => ({ ...item, orig: null }));
  const added = mine
    .filter((item) => item.orig === null && !item.removed)
    .filter((item) => !stored.some((other) => same(list, other.value, item.value)));
  return [...merged, ...gone, ...added];
}

/** New items of `items` whose number is taken now get the next free one. */
function renumbered(
  items: readonly DraftItem<WeightedFields>[],
  mine: readonly DraftItem<WeightedFields>[],
  before: number,
  used: number,
): DraftItem<WeightedFields>[] {
  const fresh = new Set(mine.filter((item) => item.orig === null).map((item) => item.id));
  const taken = new Set(items.filter((item) => !fresh.has(item.id)).map((item) => item.value.n));
  let next = Math.max(used, 0, ...items.map((item) => Number(item.value.n) || 0));
  return items.map((item) => {
    const n = item.value.n;
    const clashes = fresh.has(item.id) && (taken.has(n) || (n > before && n <= used));
    return clashes ? { ...item, value: { ...item.value, n: ++next } } : item;
  });
}

/** Whether a hard rule, plus or minus has nothing typed in it yet; such a new item is dropped when it closes. */
export function isBlank(list: ListKey, value: HardRuleFields | WeightedFields): boolean {
  if (list === 'hardRules') {
    const rule = value as HardRuleFields;
    return [rule.label, rule.fail, rule.unclear, rule.pass].every((text) => !text.trim());
  }
  const rule = value as WeightedFields;
  return !rule.text.trim() && !rule.label.trim();
}

/**
 * Whether the draft differs from `active` in the weights and labels only: the agent judges by the rest, so the server
 * scores the evaluated vacancies again and sends none back to evaluation.
 */
export function onlyWeightsChanged(draft: CriteriaDraft, active: CriteriaVersion | null): boolean {
  if (active === null) return false;
  const unweighted = (body: CriteriaBody) =>
    JSON.stringify({
      ...body,
      hardRules: body.hardRules.map(({ key, fail, unclear, pass, countries }) => ({
        key,
        fail,
        unclear,
        pass,
        countries,
      })),
      plus: body.plus.map(({ n, text }) => ({ n, text })),
      minus: body.minus.map(({ n, text }) => ({ n, text })),
    });
  const body = toBody(draft);
  const saved = toBody(toDraft(active));
  return unweighted(body) === unweighted(saved) && JSON.stringify(body) !== JSON.stringify(saved);
}

/**
 * The next free number of a list of pluses or minuses: after every number the draft holds, removed ones included, and
 * after `used`, the highest number any version had. A removed number is not given again.
 */
export function nextNumber(items: readonly DraftItem<WeightedFields>[], used = 0): number {
  const numbers = items.flatMap((item) => [Number(item.value.n) || 0, item.orig?.n ?? 0]);
  return Math.max(used, 0, ...numbers) + 1;
}

/** A weight with the sign of its list: 5 typed among the minuses is −5. */
export function signedWeight(side: 'plus' | 'minus', typed: number): number {
  const size = Math.abs(Number(typed) || 0);
  return side === 'minus' ? -size : size;
}

/** Pluses or minuses strongest first: by the size of the weight, then in the order they were added (by number). */
export function strongestFirst(
  items: readonly DraftItem<WeightedFields>[],
  weightOf: (item: DraftItem<WeightedFields>) => number = (item) => item.value.weight,
): DraftItem<WeightedFields>[] {
  return [...items].sort(
    (a, b) =>
      Math.abs(weightOf(b)) - Math.abs(weightOf(a)) ||
      (Number(a.value.n) || 0) - (Number(b.value.n) || 0),
  );
}

/**
 * The key the server will make of a rule's name, for a preview: lower-case Latin words joined by `_`. The server also
 * drops diacritics and numbers a key that is taken.
 */
export function keyPreview(label: string): string {
  return label
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '_')
    .replace(/^_+|_+$/g, '');
}

/** What a plus or minus is called: its label, or its text up to the first colon. */
export function weightedName(rule: WeightedFields): string {
  return ruleName({ n: rule.n, text: rule.text, weight: rule.weight, label: rule.label });
}
