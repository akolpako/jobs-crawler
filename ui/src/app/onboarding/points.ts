import type { Catalog } from '../i18n/en';

export type PlusKey = 'stack' | 'scale' | 'product' | 'salaryTarget' | 'remote';
export type MinusKey = 'consulting' | 'redFlags' | 'salaryFloor' | 'commute' | 'frontend';
export type PointKey = PlusKey | MinusKey;
export type Side = 'plus' | 'minus';

/** A plus or a minus of page 6. `text` is `null` while the point keeps the text of the catalog. */
export interface Point {
  /** `null` for an own point. */
  readonly key: PointKey | null;
  readonly text: string | null;
  /** From 1 to 5; a minus counts it negative. */
  readonly weight: number;
  readonly on: boolean;
  /** The sum of a salary point as typed; `null` for the other points. */
  readonly sum: string | null;
}

export interface Points {
  readonly plus: readonly Point[];
  readonly minus: readonly Point[];
}

export const MIN_WEIGHT = 1;
export const MAX_WEIGHT = 5;

const SALARY: ReadonlySet<PointKey> = new Set(['salaryTarget', 'salaryFloor']);

function point(key: PointKey, weight: number, on: boolean): Point {
  return { key, text: null, weight, on, sum: SALARY.has(key) ? '' : null };
}

/** The points as Onboarding proposes them; "Stack" is on when page 3 has a technology. */
export function defaultPoints(withStack: boolean): Points {
  return {
    plus: [
      point('stack', 3, withStack),
      point('scale', 2, true),
      point('product', 1, true),
      point('salaryTarget', 2, false),
      point('remote', 1, false),
    ],
    minus: [
      point('consulting', 2, true),
      point('redFlags', 2, true),
      point('salaryFloor', 2, false),
      point('commute', 1, false),
      point('frontend', 2, false),
    ],
  };
}

export function ownPoint(): Point {
  return { key: null, text: null, weight: 1, on: true, sum: null };
}

export function asProposed(points: Points, withStack: boolean): boolean {
  return JSON.stringify(points) === JSON.stringify(defaultPoints(withStack));
}

export type PointWords = Catalog['onboarding']['points'];

/** The text of a point; `tech` are the technologies among the search words. */
export function pointText(p: Point, words: PointWords, tech: readonly string[]): string {
  if (p.text !== null) return p.text;
  if (p.key === null) return words.ownText;
  return p.key === 'stack' ? words.stack(tech) : words.texts[p.key];
}

/** The short name of a point: in the live score and the names of its controls. */
export function pointShort(p: Point, words: PointWords): string {
  return p.key === null ? words.ownShort : words.shorts[p.key];
}

/** Digits with spaces; a currency code may stand before them, after them or on both sides. */
const SUM = /^([A-Za-z]{3} ?)?[\d ]*\d[\d ]*( ?[A-Za-z]{3})?$/;

/** The currency of one of several sums; `null` unless it is a sum with exactly one code. */
function codeOfSum(sum: string): string | null {
  const [, before, after] = SUM.exec(sum.trim()) ?? [];
  if (before && after) return null;
  return (before ?? after)?.trim().toUpperCase() ?? null;
}

/** Sums separated by commas or semicolons, one per currency with its code, none of `currencies` missing. */
function sumInEach(typed: string, currencies: readonly string[]): boolean {
  const codes = typed.split(/[,;]/).map(codeOfSum);
  return (
    !codes.includes(null) &&
    new Set(codes).size === codes.length &&
    currencies.every((c) => codes.includes(c))
  );
}

/** A salary point on without the sum asked for: one sum, or one in each of several `currencies`. */
export function sumBad(p: Point, currencies: readonly string[]): boolean {
  if (!p.on || p.sum === null) return false;
  return currencies.length > 1 ? !sumInEach(p.sum, currencies) : !SUM.test(p.sum.trim());
}

/** One row of the live score: what the invented vacancy has and its score. */
export interface ScoreRow {
  readonly what: string;
  readonly score: number;
}

/**
 * Two invented vacancies scored as the server scores them (`Score.of`: `round(100 · (raw − min) / (max − min))`);
 * `null` when nothing is on and no score can be counted.
 */
export function liveScore(points: Points, words: PointWords): readonly [ScoreRow, ScoreRow] | null {
  const max = points.plus.filter((p) => p.on).reduce((sum, p) => sum + p.weight, 0);
  const min = -points.minus.filter((p) => p.on).reduce((sum, p) => sum + p.weight, 0);
  if (max === min) return null;
  const score = (raw: number) => Math.round((100 * (raw - min)) / (max - min));
  const minus = points.minus.find((p) => p.on);
  if (!max && minus) {
    return [
      { what: words.live.noMinus, score: score(0) },
      { what: words.live.onlyMinus(pointShort(minus, words)), score: score(-minus.weight) },
    ];
  }
  if (!minus) {
    return [
      { what: words.live.allPlus, score: score(max) },
      { what: words.live.halfPlus, score: score(max / 2) },
    ];
  }
  return [
    {
      what: words.live.allPlusAndMinus(pointShort(minus, words)),
      score: score(max - minus.weight),
    },
    { what: words.live.halfPlusNoMinus, score: score(max / 2) },
  ];
}

/** The band of a score as Review colours it. */
export function band(score: number): string {
  if (score >= 80) return 'green';
  return score >= 50 ? 'yellow' : '';
}
