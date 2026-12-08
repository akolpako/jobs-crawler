import { norm } from './words';

/** Where a word of a list stands in a title. */
export interface Hit {
  readonly word: string;
  readonly start: number;
  readonly length: number;
}

/** What the two lists of page 4 do to one title: the required word found and the stop word found. */
export interface TitleVerdict {
  readonly title: string;
  readonly need: Hit | null;
  readonly stop: Hit | null;
}

const LETTER = String.raw`[\p{L}\p{N}]`;

/**
 * Where `word` stands in `title`, `null` when it does not. A required word is found anywhere, a stop word only as a
 * whole word; `*` at the end of either is "a word that starts with". A word with `*` inside matches nothing.
 */
export function hit(word: string, title: string, whole: boolean): Hit | null {
  const w = norm(word);
  const star = w.endsWith('*');
  const base = star ? w.slice(0, -1) : w;
  if (!base || base.includes('*')) return null;
  const core = base.replace(/[.*+?^${}()|[\]\\]/g, String.raw`\$&`);
  const pattern =
    whole || star ? `(?<!${LETTER})${core}${star ? `${LETTER}*` : `(?!${LETTER})`}` : core;
  const match = new RegExp(pattern, 'iu').exec(title);
  return match ? { word, start: match.index, length: match[0].length } : null;
}

function first(list: readonly string[], title: string, whole: boolean): Hit | null {
  for (const word of list) {
    const found = hit(word, title, whole);
    if (found) return found;
  }
  return null;
}

/** The verdict on `title`: it passes with a required word and without a stop word. */
export function verdict(
  title: string,
  pass: readonly string[],
  fail: readonly string[],
): TitleVerdict {
  return { title, need: first(pass, title, false), stop: first(fail, title, true) };
}

/** A part of a title: plain text, or the word that decided, marked as required (`yes`) or stop (`no`). */
export interface TitlePart {
  readonly text: string;
  readonly mark: '' | 'yes' | 'no';
}

/** The title cut into parts around the words that decided, in their order. */
export function titleParts(v: TitleVerdict): TitlePart[] {
  const marks = [
    v.stop && { ...v.stop, mark: 'no' as const },
    v.need && { ...v.need, mark: 'yes' as const },
  ]
    .filter((m) => !!m)
    .sort((a, b) => a.start - b.start);
  const parts: TitlePart[] = [];
  let at = 0;
  for (const m of marks) {
    if (m.start < at) continue;
    if (m.start > at) parts.push({ text: v.title.slice(at, m.start), mark: '' });
    parts.push({ text: v.title.slice(m.start, m.start + m.length), mark: m.mark });
    at = m.start + m.length;
  }
  if (at < v.title.length) parts.push({ text: v.title.slice(at), mark: '' });
  return parts;
}

/** Why a list word is refused: `*` stands only at the end. */
export function starInside(word: string): boolean {
  return word.slice(0, -1).includes('*');
}
