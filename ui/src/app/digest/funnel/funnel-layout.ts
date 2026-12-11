/** A step of the funnel as it is drawn: its name, its count and the branches that leave it. */
export interface FunnelStepText {
  readonly name: string;
  readonly count: number;
  /** What a screen reader hears for the step: its name and exact count. */
  readonly said: string;
  /** The bubble of a count written short: the exact number. */
  readonly exact: string;
  readonly branches: readonly FunnelBranchText[];
}

/** A branch with the one or two words under its number and the whole phrase of its bubble. */
export interface FunnelBranchText {
  readonly count: number;
  readonly word: string;
  readonly phrase: string;
  /** Still in the pipeline, rather than out of it. */
  readonly waiting: boolean;
}

export interface FunnelRect {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

export interface StepMark {
  readonly x: number;
  readonly name: string;
  readonly short: string;
  readonly said: string;
  /** The exact count when the short one rounds it; `null` when the short one is exact. */
  readonly tip: string | null;
  readonly node: FunnelRect;
  /** The band to the next step; `null` at the last. */
  readonly flow: string | null;
}

export interface BranchMark {
  readonly band: string;
  readonly end: FunnelRect;
  readonly labelX: number;
  readonly numberY: number;
  readonly wordY: number;
  readonly short: string;
  readonly word: string;
  readonly phrase: string;
  readonly waiting: boolean;
}

export interface FunnelDrawing {
  readonly width: number;
  readonly height: number;
  readonly steps: readonly StepMark[];
  readonly branches: readonly BranchMark[];
}

/** Room above the bands for the name and the count of a step. */
const TOP = 42;
/** The thickness of the first band. */
const MAIN = 34;
const NODE = 6;
/** The thinnest band, so that one vacancy of thousands still shows. */
const MIN = 3;
/** The least width left after the last step for its name and count; a longer name takes more. */
const LAST = 44;
/** The height of a branch label: its number and its word under it. */
const ROW = 30;
/** Estimated widths of a character of a label at 12px: the mono face of numbers and the face of words. */
const DIGIT = 7.2;
const LETTER = 6.8;
/** The least space between the name of a step and the next one. */
const GAP = 10;

interface Taken {
  readonly x1: number;
  readonly x2: number;
  readonly y: number;
}

/**
 * Lays out the funnel one to one in `width`, so its text keeps the sizes of the screen. The thickness of a band grows
 * with a root of its count, not in proportion, so a handful of thousands is still a band; a branch label moves down
 * past any label of an earlier step that reaches into its place.
 */
export function layoutFunnel(
  steps: readonly FunnelStepText[],
  width: number,
  short: (n: number) => string,
): FunnelDrawing {
  const xs = stepPositions(steps, width, short);
  const first = steps[0]?.count ?? 0;
  const thickness = (n: number) => Math.max(first > 0 ? MAIN * (n / first) ** 0.38 : 0, MIN);
  const taken: Taken[] = [];
  const free = (x1: number, x2: number, y: number) =>
    taken.every((b) => x2 < b.x1 || x1 > b.x2 || y + ROW <= b.y || y >= b.y + ROW);
  const marks: StepMark[] = [];
  const branches: BranchMark[] = [];
  let bottom = TOP + MAIN;
  steps.forEach((step, i) => {
    const x = xs[i];
    const next = steps[i + 1];
    const along = next ? thickness(next.count) : 0;
    let sy = TOP + along;
    let cursor = sy + 10;
    for (const branch of step.branches) {
      const t = thickness(branch.count);
      const tx = x + 18;
      const lx = tx + NODE + 4;
      const text = short(branch.count);
      const x2 = lx + Math.max(text.length * DIGIT, branch.word.length * LETTER) + 6;
      let ty = Math.max(cursor, sy);
      while (!free(tx, x2, ty)) ty += 2;
      taken.push({ x1: tx, x2, y: ty });
      branches.push({
        band: band(x + NODE, sy, tx, ty, t),
        end: { x: tx, y: ty, width: NODE, height: Math.max(t, 5) },
        labelX: lx,
        numberY: ty + 10,
        wordY: ty + 24,
        short: text,
        word: branch.word,
        phrase: branch.phrase,
        waiting: branch.waiting,
      });
      sy += t;
      cursor = ty + Math.max(t, ROW) + 4;
      bottom = Math.max(bottom, ty + Math.max(t, ROW));
    }
    const text = short(step.count);
    marks.push({
      x,
      name: step.name,
      short: text,
      said: step.said,
      tip: text === String(step.count) ? null : step.exact,
      node: { x, y: TOP, width: NODE, height: Math.max(thickness(step.count), sy - TOP) },
      flow: next ? band(x + NODE, TOP, xs[i + 1], TOP, along) : null,
    });
  });
  return { width, height: Math.ceil(bottom) + 2, steps: marks, branches };
}

/**
 * Where each step stands. Equal columns while every name and count fits its own; otherwise each step gets the room of
 * its name and the rest is shared out, so no name runs into the next. The last step keeps room for its own name.
 */
function stepPositions(
  steps: readonly FunnelStepText[],
  width: number,
  short: (n: number) => string,
): number[] {
  const room = (step: FunnelStepText) =>
    Math.max(step.name.length * LETTER, short(step.count).length * DIGIT) + GAP;
  const end = steps.at(-1);
  const last = end ? Math.max(LAST, room(end) - GAP + 4) : LAST;
  const needs = steps.slice(0, -1).map(room);
  const column = (width - last) / Math.max(needs.length, 1);
  if (needs.every((need) => need <= column)) return steps.map((_, i) => Math.round(i * column));
  const share =
    Math.max(width - last - needs.reduce((sum, need) => sum + need, 0), 0) / needs.length;
  let x = 0;
  return steps.map((_, i) => {
    const at = Math.round(x);
    x += (needs[i] ?? 0) + share;
    return at;
  });
}

/** A band of thickness `t` from one point to another, curved in the middle. */
function band(x1: number, y1: number, x2: number, y2: number, t: number): string {
  const m = (x1 + x2) / 2;
  const r = (n: number) => Math.round(n * 10) / 10;
  return (
    `M${r(x1)} ${r(y1)} C${r(m)} ${r(y1)} ${r(m)} ${r(y2)} ${r(x2)} ${r(y2)} V${r(y2 + t)} ` +
    `C${r(m)} ${r(y2 + t)} ${r(m)} ${r(y1 + t)} ${r(x1)} ${r(y1 + t)} Z`
  );
}
