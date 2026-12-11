import { FunnelStepText, layoutFunnel } from './funnel-layout';

const step = (name: string, count: number, ...branches: [number, string][]): FunnelStepText => ({
  name,
  count,
  said: `${name} ${count}`,
  exact: `${name}: ${count}`,
  branches: branches.map(([n, word]) => ({
    count: n,
    word,
    phrase: `${n} ${word}`,
    waiting: false,
  })),
});

const STEPS = [
  step('Found', 15600, [5210, 'pending'], [6890, 'filtered'], [380, 'merged']),
  step('Fully loaded', 3120, [2764, 'filtered'], [18, 'to evaluate']),
  step('Rated', 338, [41, 'new'], [259, 'rejected']),
  step('Shortlisted', 38, [6, 'to apply']),
  step('Applied', 21),
];

const short = (n: number) => (n >= 1000 ? `${(Math.round(n / 100) / 10).toString()}k` : String(n));

describe('layoutFunnel', () => {
  it('spreads the steps over the width and leaves room for the labels of the last', () => {
    const drawing = layoutFunnel(STEPS, 444, short);

    expect(drawing.steps.map((s) => s.x)).toEqual([0, 98, 196, 294, 392]);
    expect(drawing.width).toBe(444);
  });

  it('leaves more room after the last step when its name is longer', () => {
    const drawing = layoutFunnel([...STEPS.slice(0, 4), step('Bewerbungen', 21)], 444, short);

    expect(drawing.steps.at(-1)?.x).toBe(365);
  });

  it('writes a count from a thousand on short with the exact one for its bubble', () => {
    const drawing = layoutFunnel(STEPS, 444, short);

    expect(drawing.steps.map((s) => [s.short, s.tip])).toEqual([
      ['15.6k', 'Found: 15600'],
      ['3.1k', 'Fully loaded: 3120'],
      ['338', null],
      ['38', null],
      ['21', null],
    ]);
  });

  it('keeps a branch of a few vacancies of thousands a visible band', () => {
    const drawing = layoutFunnel(STEPS, 444, short);

    expect(drawing.branches.every((b) => b.end.height >= 5)).toBe(true);
    expect(drawing.branches.map((b) => b.short)).toEqual([
      '5.2k',
      '6.9k',
      '380',
      '2.8k',
      '18',
      '41',
      '259',
      '6',
    ]);
  });

  it('gives every step the room of its name on a narrow chart', () => {
    const drawing = layoutFunnel(STEPS, 340, short);
    const xs = drawing.steps.map((s) => s.x);

    expect(
      xs.slice(1).map((x, i) => x - xs[i] >= Math.floor(STEPS[i].name.length * 6.8 + 10)),
    ).toEqual([true, true, true, true]);
  });

  it('never lets two labels overlap', () => {
    const { branches } = layoutFunnel(STEPS, 300, short);
    const boxes = branches.map((b) => ({
      x: b.labelX,
      y: b.numberY - 10,
      w: Math.max(b.short.length * 7.2, b.word.length * 6.8),
      h: 30,
    }));

    expect(
      boxes.filter((a, i) =>
        boxes.some(
          (b, j) =>
            j > i && a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h,
        ),
      ),
    ).toEqual([]);
  });

  it('grows as tall as its lowest label', () => {
    const { branches, height } = layoutFunnel(STEPS, 444, short);

    expect(height).toBeGreaterThanOrEqual(Math.max(...branches.map((b) => b.wordY)));
  });

  it('draws thin bands when nothing was found yet', () => {
    const drawing = layoutFunnel([step('Found', 0), step('Applied', 0)], 300, short);

    expect(drawing.steps.map((s) => s.node.height)).toEqual([3, 3]);
  });
});
