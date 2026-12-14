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
