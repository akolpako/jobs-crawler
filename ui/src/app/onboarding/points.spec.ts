import { en } from '../i18n/en';
import { band, defaultPoints, liveScore, Points, sumBad } from './points';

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

  it.each([
    ['', true],
    ['12o 000', true],
    ['120 000', false],
  ])('a salary point on with the sum "%s" is bad: %s', (sum, bad) => {
    expect(sumBad({ key: 'salaryTarget', text: null, weight: 2, on: true, sum })).toBe(bad);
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
