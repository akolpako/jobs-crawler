/** `mine` where the user changed it from `was`, else the value stored now. */
export function mineOr<T>(was: T, mine: T, now: T): T {
  return mine === was ? now : mine;
}

/** The stored words without those the user removed from `was`, then those the user added to it. */
export function rebaseWords(
  was: readonly string[],
  mine: readonly string[],
  now: readonly string[],
): string[] {
  const removed = new Set(was.filter((word) => !mine.includes(word)));
  const added = mine.filter((word) => !was.includes(word) && !now.includes(word));
  return [...now.filter((word) => !removed.has(word)), ...added];
}

/** Lines become words: trimmed, blank lines dropped. */
export function toWords(text: string): string[] {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== '');
}

/** A text of one word per line, typed against `was`, put on top of `now`: left alone it takes the stored words. */
export function rebaseLines(was: readonly string[], mine: string, now: readonly string[]): string {
  const words = toWords(mine);
  if (words.join('\n') === was.join('\n')) return now.join('\n');
  if (now.join('\n') === was.join('\n')) return mine;
  return rebaseWords(was, words, now).join('\n');
}
