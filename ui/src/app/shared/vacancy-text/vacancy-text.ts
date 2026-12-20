import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  Injector,
  input,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { I18n } from '../../i18n/i18n';
import { TextLanguage } from './text-language';
import { lineBlocks } from '../text-lines';

/** A quote of a minus to mark in the text, with the text of the minus rule. */
export interface MinusMark {
  readonly n: number;
  readonly quote: string;
  readonly label: string;
}

/** The quotes of minuses labelled with the texts of their rules; a quote of a minus the rules lack is left out. */
export function minusMarks(
  quotes: readonly { readonly n: number; readonly quote: string }[],
  rules: readonly { readonly n: number; readonly text: string }[],
): MinusMark[] {
  return quotes.flatMap((quote) => {
    const rule = rules.find((candidate) => candidate.n === quote.n);
    return rule ? [{ n: quote.n, quote: quote.quote, label: rule.text }] : [];
  });
}

/** A piece of a line; `marked` for a quote of the filter, `minus` for the quote of a minus. */
export interface TextPiece {
  readonly text: string;
  readonly marked: boolean;
  readonly minus?: MinusMark;
}

/** A paragraph, or the items of a list that follow each other. */
export type TextBlock =
  | { readonly kind: 'p'; readonly pieces: readonly TextPiece[] }
  | { readonly kind: 'ul'; readonly items: readonly (readonly TextPiece[])[] };

/**
 * Folds characters the way the server compares a quote with the text: case, kinds of quotes and dashes, non-breaking
 * spaces. Every character stays one character, so positions in the folded text are positions in the original.
 */
function fold(text: string): string {
  return text
    .toLowerCase()
    .replace(/[‘’‚‛′`]/g, "'")
    .replace(/[“”„‟«»″]/g, '"')
    .replace(/[‐-―−]/g, '-')
    .replace(/[\u00A0\u2007\u202F\t]/g, ' ');
}

/** The folded quote with its runs of spaces made one, as the server compares it. */
function needleOf(quote: string): string {
  return fold(quote).replace(/\s+/g, ' ').trim();
}

/** Where the needle stands in the line, runs of spaces in the line counting as one; `null` when it does not. */
function find(line: string, needle: string): { start: number; end: number } | null {
  if (needle === '') return null;
  const folded = fold(line);
  let squeezed = '';
  const at: number[] = [];
  for (let i = 0; i < folded.length; i++) {
    const space = /\s/.test(folded[i]);
    if (space && squeezed.endsWith(' ')) continue;
    squeezed += space ? ' ' : folded[i];
    at.push(i);
  }
  const index = squeezed.indexOf(needle);
  if (index < 0) return null;
  return { start: at[index], end: at[index + needle.length - 1] + 1 };
}

interface Span {
  readonly start: number;
  readonly end: number;
  readonly minus?: MinusMark;
}

/**
 * Splits a line around the first place of each quote of the filter and of each minus quote. Where two would overlap,
 * an earlier quote of the filter wins over a later one and over a minus, and a lower minus over a higher one.
 */
export function markLine(
  line: string,
  quotes: readonly string[],
  minuses: readonly MinusMark[] = [],
): TextPiece[] {
  const spans: Span[] = [];
  const place = (found: { start: number; end: number } | null, minus?: MinusMark) => {
    if (found && spans.every((span) => found.end <= span.start || found.start >= span.end)) {
      spans.push({ ...found, minus });
    }
  };
  for (const quote of quotes) place(find(line, needleOf(quote)));
  for (const minus of [...minuses].sort((a, b) => a.n - b.n)) {
    place(find(line, needleOf(minus.quote)), minus);
  }
  spans.sort((a, b) => a.start - b.start);
  const pieces: TextPiece[] = [];
  let from = 0;
  for (const span of spans) {
    pieces.push({ text: line.slice(from, span.start), marked: false });
    const text = line.slice(span.start, span.end);
    pieces.push(span.minus ? { text, marked: false, minus: span.minus } : { text, marked: true });
    from = span.end;
  }
  pieces.push({ text: line.slice(from), marked: false });
  const kept = pieces.filter((piece) => piece.text !== '');
  return kept.length > 0 ? kept : [{ text: line, marked: false }];
}

/** Splits a line around the first place of each quote of the filter. */
export function markQuote(line: string, quotes: readonly string[]): TextPiece[] {
  return markLine(line, quotes);
}

/** The stored text has one line per block and list items that start with `- `. */
export function textBlocks(
  text: string,
  quotes: readonly string[],
  minuses: readonly MinusMark[] = [],
): TextBlock[] {
  return lineBlocks(text, (line) => markLine(line, quotes, minuses)).map((block): TextBlock =>
    block.kind === 'p' ? { kind: 'p', pieces: block.line } : block,
  );
}

/** The agent's translation of the text into `targetLanguage`; `text` is `null` when the original is in that language. */
export interface TextTranslation {
  readonly sourceLanguage: string;
  readonly targetLanguage: string;
  readonly text: string | null;
}

/**
 * The text of a vacancy as paragraphs and lists. The quotes of the filter are marked where they stand; the quotes of the
 * minuses are marked red, focusable, and name their minus on hover and focus. With a translation, a switch shows the
 * original or the translation, named by its language in the language of the interface, the translation first; the
 * choice is one for the app ({@link TextLanguage}). Only the original is marked, and the line above the translation says
 * so when something is.
 */
@Component({
  selector: 'app-vacancy-text',
  template: `
    @if (text() === null) {
      <div class="text-empty">{{ emptyText() ?? words().empty }}</div>
    } @else {
      @if (translated(); as translation) {
        <div class="seg" role="group" [attr.aria-label]="words().group">
          <button
            type="button"
            [attr.aria-pressed]="!shown()"
            (click)="language.translated.set(false)"
          >
            {{ words().original }} <b>{{ translation.sourceLanguage.toUpperCase() }}</b>
          </button>
          <button
            type="button"
            [attr.aria-pressed]="shown()"
            (click)="language.translated.set(true)"
          >
            {{ targetName() }}
          </button>
        </div>
        @if (shown()) {
          <p class="hint">{{ quotesMarked() ? words().hintMarked : words().hint }}</p>
        }
      }
      <div class="text" [attr.lang]="shown() ? translated()?.targetLanguage : null">
        @for (block of blocks(); track $index) {
          @if (block.kind === 'p') {
            <p>
              <ng-container
                *ngTemplateOutlet="pieces; context: { $implicit: block.pieces }"
              ></ng-container>
            </p>
          } @else {
            <ul>
              @for (item of block.items; track $index) {
                <li>
                  <ng-container
                    *ngTemplateOutlet="pieces; context: { $implicit: item }"
                  ></ng-container>
                </li>
              }
            </ul>
          }
        }
      </div>
    }
    <ng-template #pieces let-pieces>
      @for (piece of pieces; track $index) {
        @if (piece.marked) {
          <mark>{{ piece.text }}</mark>
        } @else if (piece.minus; as minus) {
          <mark
            class="minus"
            tabindex="0"
            [attr.data-minus]="minus.n"
            [attr.data-label]="minus.label"
            >{{ piece.text }}<span class="sr-only"> {{ words().minus(minus.label) }}</span></mark
          >
        } @else {
          <span>{{ piece.text }}</span>
        }
      }
    </ng-template>
  `,
  imports: [NgTemplateOutlet],
  styles: `
    :host {
      display: block;
    }
    .seg {
      display: inline-flex;
      gap: 2px;
      margin-bottom: 12px;
      padding: 4px;
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel-2);
    }
    .seg button {
      padding: 4px 10px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--muted);
      font: inherit;
      font-size: var(--t-body);
      cursor: pointer;
      white-space: nowrap;
    }
    .seg button b {
      margin-left: 4px;
      font-weight: 500;
    }
    .seg button:hover {
      color: var(--text);
    }
    .seg button[aria-pressed='true'] {
      background: var(--panel);
      color: var(--text);
      font-weight: 500;
      box-shadow: inset 0 0 0 1px var(--line-strong);
    }
    .seg button:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    .hint {
      margin: 0 0 10px;
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .text {
      max-width: 68ch;
      line-height: 1.6;
    }
    p,
    ul {
      margin: 0;
    }
    p + p,
    ul + p,
    p + ul {
      margin-top: 10px;
    }
    ul {
      padding-left: 18px;
      list-style: disc;
    }
    mark {
      padding: 1px 2px;
      border-radius: var(--r-s);
      background: var(--minus-soft);
      color: inherit;
      box-shadow: 0 0 0 1px var(--minus);
    }
    mark.minus {
      position: relative;
      background: var(--red-soft);
      box-shadow: none;
      text-decoration: underline 2px var(--red-line);
      text-underline-offset: 3px;
      cursor: help;
    }
    mark.minus:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    mark.minus::after {
      content: '\\2212  ' attr(data-label);
      position: absolute;
      left: 0;
      bottom: calc(100% + 6px);
      z-index: 2;
      width: max-content;
      max-width: 280px;
      padding: 4px 8px;
      border-radius: var(--r-m);
      background: var(--text);
      color: var(--panel);
      font-size: var(--t-meta);
      line-height: 1.4;
      white-space: normal;
      pointer-events: none;
      opacity: 0;
      visibility: hidden;
    }
    mark.minus:hover::after,
    mark.minus:focus::after {
      opacity: 1;
      visibility: visible;
    }
    .text-empty {
      padding: 28px;
      border: 1px dashed var(--line-strong);
      border-radius: var(--r-l);
      color: var(--muted);
      text-align: center;
    }
  `,
})
export class VacancyText {
  /** `null` until the text is downloaded. */
  readonly text = input.required<string | null>();
  /** The quotes of the filter to mark, one per rule. */
  readonly quotes = input<readonly string[]>([]);
  /** The quotes of the minuses to mark. */
  readonly minuses = input<readonly MinusMark[]>([]);
  /** What stands in place of a text not downloaded yet; `null` for the usual sentence. */
  readonly emptyText = input<string | null>(null);
  /** The agent's translation; none when `null`, or when the original is in the language of the translation. */
  readonly translation = input<TextTranslation | null>(null);

  protected readonly language = inject(TextLanguage);
  private readonly i18n = inject(I18n);
  protected readonly words = computed(() => this.i18n.t().shared.vacancyText);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly injector = inject(Injector);

  /** The translation when there is a text to show. */
  protected readonly translated = computed(() => {
    const translation = this.translation();
    return translation?.text ? { ...translation, text: translation.text } : null;
  });
  /** The language of the translation by its name in the language of the interface: `English`, `Английский`. */
  protected readonly targetName = computed(() =>
    this.i18n.formats().languageName(this.translated()?.targetLanguage ?? ''),
  );
  /** Whether the translation is shown instead of the original. */
  protected readonly shown = computed(
    () => this.translated() !== null && this.language.translated(),
  );

  private readonly originalBlocks = computed(() =>
    textBlocks(this.text() ?? '', this.quotes(), this.minuses()),
  );
  protected readonly blocks = computed(() => {
    const translated = this.translated();
    return this.shown() && translated ? textBlocks(translated.text, []) : this.originalBlocks();
  });
  /** Whether the original has a marked quote: a quote that is not found in the text marks nothing. */
  protected readonly quotesMarked = computed(() =>
    this.originalBlocks()
      .flatMap((block) => (block.kind === 'p' ? [block.pieces] : block.items))
      .some((line) => line.some((piece) => piece.marked || piece.minus)),
  );

  /**
   * Scrolls the quote of minus `n` into view and focuses it, which shows its minus; `false` when it is not marked.
   * Over the translation it switches to the original first, where the quotes are.
   */
  reveal(n: number): boolean {
    if (this.shown()) {
      if (!this.minuses().some((minus) => minus.n === n)) return false;
      this.language.translated.set(false);
      afterNextRender(() => this.scrollTo(n), { injector: this.injector });
      return true;
    }
    return this.scrollTo(n);
  }

  private scrollTo(n: number): boolean {
    const mark = this.markOf(n);
    if (!mark) return false;
    const still = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? true;
    mark.scrollIntoView?.({ block: 'center', behavior: still ? 'auto' : 'smooth' });
    mark.focus({ preventScroll: true });
    return true;
  }

  private markOf(n: number): HTMLElement | null {
    return this.host.nativeElement.querySelector<HTMLElement>(`mark[data-minus="${n}"]`);
  }
}
