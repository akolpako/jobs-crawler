/** A paragraph, or the items of a list that follow each other, of a stored text. */
export type LineBlock<T> =
  { readonly kind: 'p'; readonly line: T } | { readonly kind: 'ul'; readonly items: readonly T[] };

/**
 * Splits a stored text (a vacancy, a company brief) into paragraphs and lists: one line is one block, and lines that
 * start with `- ` are the items of one list while they follow each other. Blank lines are dropped; `read` turns each
 * line, without its `- `, into what the block holds.
 */
export function lineBlocks<T>(text: string, read: (line: string) => T): LineBlock<T>[] {
  const blocks: LineBlock<T>[] = [];
  for (const raw of text.split('\n')) {
    const line = raw.trim();
    if (line === '') continue;
    if (!line.startsWith('- ')) {
      blocks.push({ kind: 'p', line: read(line) });
      continue;
    }
    const item = read(line.slice(2));
    const last = blocks.at(-1);
    if (last?.kind === 'ul')
      blocks[blocks.length - 1] = { kind: 'ul', items: [...last.items, item] };
    else blocks.push({ kind: 'ul', items: [item] });
  }
  return blocks;
}
