import type { OnboardingRequest } from '../api/onboarding';
import type { Catalog } from '../i18n/en';
import type { Language } from '../i18n/language';
import { failText, flagText, HardRule, ruleName } from './hard-rules';
import { Point, pointText, Points } from './points';

/** What the request is made of: the answers as Onboarding holds them at the end. */
export interface RequestParts {
  readonly language: Language;
  readonly zone: string;
  readonly country: string;
  readonly keywords: readonly string[];
  readonly pass: readonly string[];
  readonly fail: readonly string[];
  readonly rules: readonly HardRule[];
  readonly points: Points;
  readonly tech: readonly string[];
  readonly notes: string;
  /** Every source with an adapter, to switch each on or off. */
  readonly sources: readonly string[];
  readonly sites: readonly string[];
  readonly schedule: boolean;
}

type Words = Catalog['onboarding'];

function hardRule(rule: HardRule, words: Words['rules']) {
  const fail = failText(rule, words).trim();
  const unclear = flagText(rule, words).trim();
  const pass = rule.key === 'level' || rule.key === 'language' ? rule.picks.join(', ') : '';
  return {
    key: rule.key,
    label: ruleName(rule, words).trim(),
    fail: fail || null,
    unclear: unclear || null,
    pass: pass || null,
  };
}

function rule(p: Point, n: number, sign: 1 | -1, words: Words['points'], tech: readonly string[]) {
  const text = pointText(p, words, tech).trim();
  const sum = p.sum?.trim();
  return {
    n,
    text: sum ? `${text}: ${sum}` : text,
    weight: sign * p.weight,
    label: p.key === 'redFlags' ? words.redFlagLabel : null,
  };
}

function points(
  list: readonly Point[],
  sign: 1 | -1,
  words: Words['points'],
  tech: readonly string[],
) {
  return list.filter((p) => p.on).map((p, i) => rule(p, i + 1, sign, words, tech));
}

/** The body of `POST /api/onboarding`; the texts of rules and points in the language Onboarding was walked in. */
export function onboardingRequest(parts: RequestParts, words: Words): OnboardingRequest {
  return {
    language: parts.language,
    zone: parts.zone,
    countries: [parts.country],
    keywords: parts.keywords,
    titleRules: { pass: parts.pass, fail: parts.fail },
    criteria: {
      hardRules: parts.rules.filter((r) => r.on).map((r) => hardRule(r, words.rules)),
      plus: points(parts.points.plus, 1, words.points, parts.tech),
      minus: points(parts.points.minus, -1, words.points, parts.tech),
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
