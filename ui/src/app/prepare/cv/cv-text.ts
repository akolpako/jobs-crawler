/**
 * Abbreviations whose full stop does not end a sentence, as they end the text before it:
 *
 * - a lone letter, such as the `z.` of `z. B.`, the `т.` of `т. е.` or the last one of `z.B.` and `e.g.`;
 * - letters joined by full stops without a space and ending in a longer part, such as `z.Zt.`; `Node.js.` is not one, as
 *   each part before the last is one letter;
 * - the common German, English and Russian ones written as a word.
 */
const ABBREVIATION =
  /(?<!\p{L})(?:(?:\p{L}\.)+\p{L}{1,3}|bspw|bzw|ca|etc|evtl|exkl|ggf|inkl|sog|usw|vgl|zzgl|max|min|approx|excl|incl|resp|vs|Dr|Nr|Prof|Sr|напр|\p{L})\.$/iu;

/**
 * The first sentence of a text and the rest, both trimmed; the rest is empty for a text of one sentence. A full stop of
 * an abbreviation such as `e.g.` does not end the sentence.
 */
export function firstSentence(text: string): readonly [string, string] {
  const trimmed = text.trim();
  const ends = /[.?!…]\s+/g;
  for (let match = ends.exec(trimmed); match; match = ends.exec(trimmed)) {
    const head = trimmed.slice(0, match.index + 1);
    if (ABBREVIATION.test(head)) continue;
    return [head, trimmed.slice(match.index + match[0].length).trim()];
  }
  return [trimmed, ''];
}
