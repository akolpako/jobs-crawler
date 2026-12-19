import { LineBlock, lineBlocks } from '../text-lines';

/** A line of a brief as it is shown. */
export interface BriefLine {
  readonly text: string;
  /** Characters at the start that are a heading or a label, so no sentence ends inside them; 0 without one. */
  readonly label: number;
}

const STAR_OR_PLUS_ITEM = /^[ \t]*[*+][ \t]+/gm;
const HEADING = /^#{1,6}\s+/;
const LEADING_BOLD = /^(\*\*\*|\*\*|___|__)(?=\S)(.*?\S)\1/;
/** A bold opening of up to this many words names what follows; a longer one is a sentence of its own. */
const LABEL_WORDS = 3;
const LINK = /\[([^\]]+)\]\(((?:[^()\s]|\([^()\s]*\))+)\)/g;
/** Code and addresses, whose asterisks and underscores are not markup. */
const VERBATIM = /`([^`]+)`|https?:\/\/[^\s`]*[^\s`*_.,;:!?)\]'"]/g;
const EMPHASIS = [
  /\*\*(?=\S)(.*?\S)\*\*/g,
  /(?<![\p{L}\p{N}_])__(?=\S)(.*?\S)__(?![\p{L}\p{N}_])/gu,
  /(?<![\p{L}\p{N}*])\*(?=[^\s*])([^*]*[^\s*])\*(?![\p{L}\p{N}*])/gu,
  /(?<![\p{L}\p{N}_])_(?=[^\s_])(.*?[^\s_])_(?![\p{L}\p{N}_])/gu,
];

/**
 * A brief as paragraphs and lists, without the signs of Markdown: a brief is asked for as plain text, but a model may
 * mark it up all the same, and stored ones are.
 */
export function briefBlocks(brief: string): LineBlock<BriefLine>[] {
  return lineBlocks(brief.replace(STAR_OR_PLUS_ITEM, '- '), readLine);
}

/** The first sentence of a brief with the headings above it, and the rest of the brief. */
export function splitLead(blocks: readonly LineBlock<BriefLine>[]): {
  lead: readonly LineBlock<BriefLine>[];
  rest: readonly LineBlock<BriefLine>[];
} {
  const at = blocks.findIndex((block) => !isHeading(block));
  if (at < 0) return { lead: blocks, rest: [] };
  const first = blocks[at];
  const others = blocks.slice(at + 1);
  if (first.kind !== 'p') return { lead: blocks.slice(0, at + 1), rest: others };
  const { text, label } = first.line;
  const [sentence, ...more] = text.slice(label).split(/(?<=[.!?])\s+/);
  return {
    lead: [...blocks.slice(0, at), paragraph(text.slice(0, label) + sentence, label)],
    rest: more.length > 0 ? [paragraph(more.join(' ')), ...others] : others,
  };
}

function paragraph(text: string, label = 0): LineBlock<BriefLine> {
  return { kind: 'p', line: { text, label } };
}

function isHeading(block: LineBlock<BriefLine>): boolean {
  return block.kind === 'p' && block.line.label === block.line.text.length;
}

function readLine(line: string): BriefLine {
  const headed = line.replace(HEADING, '');
  const text = unmarked(headed);
  return { text, label: headed === line ? labelLength(line, text) : text.length };
}

/** A line that is bold as a whole is a heading too. */
function labelLength(line: string, text: string): number {
  const bold = LEADING_BOLD.exec(line);
  if (!bold) return 0;
  const [marked, , words] = bold;
  if (/^[\s:.]*$/.test(line.slice(marked.length))) return text.length;
  const label = unmarked(words);
  if (label.split(/\s+/).length > LABEL_WORDS) return 0;
  return label.length + (/^[.!?:]*/.exec(text.slice(label.length))?.[0].length ?? 0);
}

/** A link keeps its address behind its text, so that the source of a fact is not lost. */
function unmarked(line: string): string {
  const verbatim: string[] = [];
  let text = line
    .replace(LINK, '$1 ($2)')
    .replace(VERBATIM, (found, code?: string) => `\uE000${verbatim.push(code ?? found) - 1}\uE001`);
  for (const sign of EMPHASIS) text = text.replace(sign, '$1');
  return text.replace(/\uE000(\d+)\uE001/g, (_, index) => verbatim[Number(index)]);
}
