import type { OnboardingRequest } from '../api/onboarding';
import type { Catalog } from '../i18n/en';
import type { Language } from '../i18n/language';
import { failText, flagText, HardRule, ruleName, RuleScope } from './hard-rules';
import { Point, pointText, Points } from './points';

/** What the request is made of: the answers as Onboarding holds them at the end. */
export interface RequestParts {
  readonly language: Language;
  readonly zone: string;
  readonly countries: readonly string[];
  /** The currencies of the chosen countries: with one, a sum of digits is written with it. */
  readonly currencies: readonly string[];
  readonly scope: RuleScope;
  readonly keywords: readonly string[];
  readonly pass: readonly string[];
  readonly fail: readonly string[];
  readonly rules: readonly HardRule[];
  readonly points: Points;
  readonly tech: readonly string[];
  readonly notes: string;
  /** Every source page 7 shows, to switch each on or off. */
  readonly sources: readonly string[];
  readonly sites: readonly string[];
  readonly schedule: boolean;
}

type Words = Catalog['onboarding'];

function hardRule(rule: HardRule, words: Words['rules'], parts: RequestParts) {
  const { scope } = parts;
  const fail = failText(rule, words, scope).trim();
  const unclear = flagText(rule, words, scope).trim();
  const pass = rule.key === 'level' || rule.key === 'language' ? rule.picks.join(', ') : '';
  return {
    key: rule.key,
    label: ruleName(rule, words).trim(),
    fail: fail || null,
    unclear: unclear || null,
    pass: pass || null,
    countries: rule.key === 'country' && fail ? parts.countries : [],
  };
}

/** What a point is written from besides itself. */
interface PointContext {
  readonly words: Words['points'];
  readonly tech: readonly string[];
  readonly currencies: readonly string[];
}

/** A sum of digits takes the one currency of the countries; with several, the user writes it. */
function withCurrency(sum: string, currencies: readonly string[]): string {
  return currencies.length === 1 && !/\p{L}/u.test(sum) ? `${sum} ${currencies[0]}` : sum;
}

function rule(p: Point, n: number, sign: 1 | -1, context: PointContext) {
  const { words, tech } = context;
  const text = pointText(p, words, tech).trim();
  const sum = p.sum?.trim();
  return {
    n,
    text: sum ? `${text}: ${withCurrency(sum, context.currencies)}` : text,
    weight: sign * p.weight,
    label: p.key === 'redFlags' ? words.redFlagLabel : null,
  };
}

function points(list: readonly Point[], sign: 1 | -1, context: PointContext) {
  return list.filter((p) => p.on).map((p, i) => rule(p, i + 1, sign, context));
}

/**
 * The body of `POST /api/onboarding`; the texts of rules and points in the language Onboarding was walked in. A
 * Languages rule with every language chosen rejects and marks nothing and is left out. The Country rule, while it
 * rejects, names the picked countries as the ones it allows.
 */
export function onboardingRequest(parts: RequestParts, words: Words): OnboardingRequest {
  const context = { words: words.points, tech: parts.tech, currencies: parts.currencies };
  return {
    language: parts.language,
    zone: parts.zone,
    countries: parts.countries,
    keywords: parts.keywords,
    titleRules: { pass: parts.pass, fail: parts.fail },
    criteria: {
      hardRules: parts.rules
        .filter((r) => r.on)
        .map((r) => hardRule(r, words.rules, parts))
        .filter((r) => r.key !== 'language' || r.fail || r.unclear),
      plus: points(parts.points.plus, 1, context),
      minus: points(parts.points.minus, -1, context),
      notes: parts.notes,
    },
    sources: parts.sources.map((id) => ({ id, enabled: parts.sites.includes(id) })),
    schedule: { enabled: parts.schedule },
  };
}

/** The page that holds a part the server refused: `invalid_part` names the part. */
export function pageOfPart(part: unknown): number | null {
  switch (part) {
    case 'language':
      return 1;
    case 'countries':
      return 2;
    case 'keywords':
      return 3;
    case 'titleRules':
      return 4;
    case 'criteria':
      return 5;
    case 'sources':
    case 'schedule':
      return 7;
    default:
      return null;
  }
}
