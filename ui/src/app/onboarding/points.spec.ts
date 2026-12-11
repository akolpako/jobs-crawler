import { en } from '../i18n/en';
import { band, defaultPoints, liveScore, Point, Points, sumBad } from './points';

const W = en.onboarding.points;

function without(points: Points, side: 'plus' | 'minus'): Points {
  return { ...points, [side]: points[side].map((p) => ({ ...p, on: false })) };
}

describe('points', () => {
  it('scores two invented vacancies as the server does: 80 and 70 by default', () => {
    expect(liveScore(defaultPoints(true), W)).toEqual([
      { what: 'All pluses and the minus “Consulting”', score: 80 },
      { what: 'Half of the pluses, no minus', score: 70 },
    ]);
  });

  it('shows all and half of the pluses without minuses, and only minuses without pluses', () => {
    expect(liveScore(without(defaultPoints(true), 'minus'), W)?.map((r) => r.score)).toEqual([
      100, 50,
    ]);
    expect(liveScore(without(defaultPoints(true), 'plus'), W)).toEqual([
      { what: 'No minus', score: 100 },
      { what: 'Only the minus “Consulting”', score: 50 },
    ]);
  });

  it('counts no score when nothing is on', () => {
    expect(liveScore(without(without(defaultPoints(false), 'plus'), 'minus'), W)).toBeNull();
  });

  it('turns Stack off without a technology', () => {
    expect(defaultPoints(false).plus[0].on).toBe(false);
  });

  const salary = (sum: string, on = true): Point => ({
    key: 'salaryTarget',
    text: null,
    weight: 2,
    on,
    sum,
  });

  it.each([
    ['', true],
    ['12o 000', true],
    ['120,000', true],
    ['120000 CHF, 90000 EUR', true],
    ['120 000', false],
    ['CHF 120000', false],
    ['120000CHF', false],
  ])('with one currency a salary point on with the sum "%s" is bad: %s', (sum, bad) => {
    expect(sumBad(salary(sum), ['CHF'])).toBe(bad);
  });

  it.each([
    ['120000 CHF, 90000 EUR', false],
    ['CHF 120 000; eur 90 000', false],
    [' 90000EUR,120000CHF ', false],
    ['120000 CHF, 90000 EUR, 80000 GBP', false],
    ['', true],
    ['120000', true],
    ['120000, 90000', true],
    ['120000 CHF', true],
    ['120000 CHF, 90000', true],
    ['120000 CHF, 90000 USD', true],
    ['120000 CHF, 110000 CHF, 90000 EUR', true],
    ['CHF 120000 EUR, 90000 EUR', true],
    ['120,000 CHF, 90000 EUR', true],
    ['120000 CHF 90000 EUR', true],
    ['120000 CHF, 90000 EUR,', true],
    ['12o000 CHF, 90000 EUR', true],
  ])('with two currencies a salary point on with the sums "%s" is bad: %s', (sum, bad) => {
    expect(sumBad(salary(sum), ['CHF', 'EUR'])).toBe(bad);
  });

  it('asks no sum of a salary point switched off', () => {
    expect(sumBad(salary('', false), ['CHF', 'EUR'])).toBe(false);
  });

  it.each([
    [80, 'green'],
    [79, 'yellow'],
    [50, 'yellow'],
    [49, ''],
  ])('puts %s in the band "%s"', (score, expected) => {
    expect(band(score)).toBe(expected);
  });
});
