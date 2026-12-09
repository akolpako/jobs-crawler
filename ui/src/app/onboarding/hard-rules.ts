import type { Catalog } from '../i18n/en';
import { norm } from './words';

/** The keys of the built-in rules; the same in every language. */
export type RuleKey =
  'level' | 'language' | 'country' | 'employment' | 'client' | 'office' | 'role' | 'domain';

export const LEVELS: readonly string[] = ['Junior', 'Mid', 'Senior', 'Lead'];
/** The language of work every country offers, by its own name. */
export const ENGLISH = 'English';

/**
 * What the rules take from the chosen countries: the languages of work by their own names (English first), those
 * chosen from the start, and the names of the countries in the language of the interface.
 */
export interface RuleScope {
  readonly languages: readonly string[];
  readonly firstLanguages: readonly string[];
  readonly countries: readonly string[];
}

/**
 * A rule of page 5 as the user left it. `fail` and `flag` are `null` while the rule keeps the text of the catalog
 * (in the language of page 1); `flag` is `''` for a rule without a mark.
 */
export interface HardRule {
  /** `null` for an own rule. */
  readonly key: RuleKey | null;
  /** The name of an own rule; a built-in rule takes its name from the catalog. */
  readonly name: string;
  readonly on: boolean;
  /** The chosen levels or languages; empty for the other rules. */
  readonly picks: readonly string[];
  readonly fail: string | null;
  readonly flag: string | null;
  /** The field "Пометить, если…" is open. */
  readonly markOpen: boolean;
  /** The row is open. */
  readonly open: boolean;
  /** The user has left the row once: an own rule shows what it lacks. */
  readonly touched: boolean;
}

const BUILT_IN: readonly RuleKey[] = [
  'level',
  'language',
  'country',
  'employment',
  'client',
  'office',
  'role',
  'domain',
];
const OFF_BY_DEFAULT: ReadonlySet<RuleKey> = new Set(['office', 'role', 'domain']);
/** The rules whose condition is the user's own and must be written while they are on. */
const WRITTEN: ReadonlySet<RuleKey> = new Set(['role', 'domain']);

/** The levels a Level rule starts with, and gets back when it is switched on with none. */
export const DEFAULT_LEVELS: readonly string[] = ['Senior', 'Lead'];

function builtIn(key: RuleKey, scope: RuleScope): HardRule {
  return {
    key,
    name: '',
    on: !OFF_BY_DEFAULT.has(key),
    picks: key === 'level' ? DEFAULT_LEVELS : key === 'language' ? scope.firstLanguages : [],
    fail: WRITTEN.has(key) ? '' : null,
    flag: null,
    markOpen: key === 'client',
    open: false,
    touched: false,
  };
}

/** The rules as Onboarding proposes them. */
export function defaultRules(scope: RuleScope): HardRule[] {
  return BUILT_IN.map((key) => builtIn(key, scope));
}

/** A new own rule, open, with the name to be replaced. */
export function ownRule(name: string): HardRule {
  return {
    key: null,
    name,
    on: true,
    picks: [],
    fail: '',
    flag: '',
    markOpen: false,
    open: true,
    touched: false,
  };
}

/** What a rule writes; open rows and touched fields are not part of it. */
function essence(rule: HardRule): unknown[] {
  return [rule.key, rule.name, rule.on, rule.picks, rule.fail, rule.flag];
}

/** The rules are as proposed: "Пропустить" leaves them so. */
export function asProposed(rules: readonly HardRule[], scope: RuleScope): boolean {
  return JSON.stringify(rules.map(essence)) === JSON.stringify(defaultRules(scope).map(essence));
}

/** The texts of the rules in one language. */
export type RuleWords = Catalog['onboarding']['rules'];

export function ruleName(rule: HardRule, words: RuleWords): string {
  return rule.key ? words.names[rule.key] : rule.name;
}

function others(rule: HardRule, scope: RuleScope): string[] {
  const all = rule.key === 'level' ? LEVELS : scope.languages;
  return all.filter((v) => !rule.picks.includes(v));
}

/** Whether the rule is built from chips (Level, Languages) rather than written. */
export function picked(rule: HardRule): boolean {
  return rule.key === 'level' || rule.key === 'language';
}

/** Whether the rule must say what it rejects while it is on. */
export function written(rule: HardRule): boolean {
  return rule.key === null || WRITTEN.has(rule.key);
}

/** What the rule rejects, as the line says it; empty when it rejects nothing. */
export function failText(rule: HardRule, words: RuleWords, scope: RuleScope): string {
  if (rule.key === 'level') return words.levelFail(others(rule, scope));
  if (rule.key === 'language') {
    const rest = others(rule, scope);
    return rest.length ? words.languageFail(rest) : '';
  }
  const fail = (rule.fail ?? defaultFail(rule.key, words, scope)).trim();
  if (!fail) return '';
  return rule.key === 'domain' ? `${words.domainPrefix}: ${fail}` : fail;
}

/** The text a field "Отсеять, если…" holds. */
export function failField(rule: HardRule, words: RuleWords, scope: RuleScope): string {
  return rule.fail ?? defaultFail(rule.key, words, scope);
}

function defaultFail(key: RuleKey | null, words: RuleWords, scope: RuleScope): string {
  switch (key) {
    case 'country':
      return words.countryFail(scope.countries);
    case 'employment':
    case 'office':
      return words.fails[key];
    case null:
    case 'level':
    case 'language':
    case 'client':
    case 'role':
    case 'domain':
      return '';
  }
}

/** What the rule marks; empty when it marks nothing. */
export function flagText(rule: HardRule, words: RuleWords, scope: RuleScope): string {
  if (rule.flag !== null) return rule.flag;
  switch (rule.key) {
    case 'language': {
      const rest = others(rule, scope);
      return rest.length ? words.languageFlag(rest) : '';
    }
    case 'client':
    case 'office':
      return words.flags[rule.key];
    case null:
    case 'level':
    case 'country':
    case 'employment':
    case 'role':
    case 'domain':
      return '';
  }
}

/** What a rule lacks: an own rule its name, a name of its own or its "Отсеять, если…"; Role and Domain their text. */
export type RuleGap = '' | 'name' | 'twice' | 'fail';

export function gap(rules: readonly HardRule[], at: number, words: RuleWords): RuleGap {
  const rule = rules[at];
  if (rule.key !== null) return written(rule) && rule.on && !(rule.fail ?? '').trim() ? 'fail' : '';
  if (!rule.name.trim()) return 'name';
  const name = norm(rule.name);
  if (rules.some((other, i) => i !== at && norm(ruleName(other, words)) === name)) return 'twice';
  return (rule.fail ?? '').trim() ? '' : 'fail';
}

/** The first rule that keeps "Дальше" inactive and why. */
export function firstGap(
  rules: readonly HardRule[],
  words: RuleWords,
): { rule: HardRule; gap: RuleGap } | null {
  for (let i = 0; i < rules.length; i++) {
    const found = gap(rules, i, words);
    if (found) return { rule: rules[i], gap: found };
  }
  return null;
}

/** The line under the field of a row: what it lacks, said from the start. */
export function ruleMessage(rules: readonly HardRule[], at: number, words: RuleWords): string {
  const rule = rules[at];
  if (rule.key === null) {
    const found = gap(rules, at, words);
    return found ? words.lacks[found] : '';
  }
  return written(rule) && !(rule.fail ?? '').trim() ? words.lacks.writeOrOff : '';
}

/** The row shows its gap in red: a built-in rule at once, an own one after the user left it. */
export function shownGap(rules: readonly HardRule[], at: number, words: RuleWords): boolean {
  const rule = rules[at];
  if (rule.key === null && !rule.touched) return false;
  return gap(rules, at, words) !== '';
}
