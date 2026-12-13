/**
 * Abbreviations whose full stop does not end a sentence, as they end the text before it. A lone letter is the first half
 * of a spaced one, such as the `z.` of `z. B.` or the `т.` of `т. е.`.
 */
const ABBREVIATION =
  /(?<!\p{L})(?:e\.g|i\.e|z\.\s?B|d\.\s?h|u\.\s?a|bzw|т\.\s?е|т\.\s?к|напр|\p{L})\.$/iu;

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
