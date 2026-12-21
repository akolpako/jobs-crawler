import { WriteControl } from '../writes';
import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ComparedSide, Comparison } from '../../api/duplicate';
import { LoadProblem } from '../load-problem/load-problem';
import { Pill } from '../pill/pill';
import { PlaceName } from '../place/place';
import { SiteBadge } from '../site-badge/site-badge';
import { statusPill } from '../status-words';
import { I18n } from '../../i18n/i18n';
import { Tip } from '../tip/tip';

/** A site by its id, as its adapter declares it. */
export type SiteMarks = Readonly<
  Record<
    string,
    { readonly name: string; readonly letter: string | null; readonly color: string | null }
  >
>;

/** What the user can do with the pair: Split a merged one, Merge (and Not a duplicate when the two are linked). */
export type CompareActions = 'split' | 'merge' | 'merge-or-keep';

/** A run of a text: in both texts, only in this one, or a line our adapter adds and that is not compared. */
interface Part {
  readonly text: string;
  readonly kind: 'common' | 'own' | 'skipped' | 'plain';
}

/** The text of a side cut into its parts; what lies between chunks of different kinds is plain. */
export function textParts(side: ComparedSide): Part[] {
  const text = side.text ?? '';
  const parts: Part[] = [];
  let at = 0;
  for (const chunk of side.chunks) {
    if (chunk.start > at) parts.push({ text: text.slice(at, chunk.start), kind: 'plain' });
    parts.push({ text: text.slice(chunk.start, chunk.end), kind: chunk.kind });
    at = Math.max(at, chunk.end);
  }
  if (at < text.length) parts.push({ text: text.slice(at), kind: 'plain' });
  return parts;
}

/**
 * Compare: two postings side by side over the whole window, a modal dialog. The text both have is quiet, what only
 * one has is marked, the lines our adapters add are struck (not compared); the server cut both texts the way it
 * compares them. Under 900px tabs show one text at a time. Split on a merged pair, else Merge and, for a linked pair,
 * Not a duplicate; `done` replaces them with what happened. A failed read is a `problem` row with Retry (`retried`),
 * alone while there are no texts to show. Esc and Close end it (`closed`).
 */
@Component({
  selector: 'app-compare',
  imports: [Tip, Pill, PlaceName, SiteBadge, LoadProblem, WriteControl],
  template: `
    <dialog
      #dialog
      class="cmp"
      [class.bare]="!comparison()"
      aria-labelledby="cmp-title"
      (close)="closed.emit()"
    >
      <div class="cmp-head">
        <div>
          <h2 id="cmp-title">{{ t().shared.compare.title }}</h2>
          @if (line()) {
            <p class="cmp-sig">{{ line() }}</p>
          }
        </div>
        <button type="button" class="btn" (click)="close()">
          {{ t().shared.actions.close }} <kbd aria-hidden="true">Esc</kbd>
        </button>
      </div>
      @if (problem(); as text) {
        <app-load-problem class="cmp-problem" [text]="text" (retried)="retried.emit()" />
      }
      @if (comparison()) {
        <div class="cmp-actions" aria-live="polite">
          @if (done(); as text) {
            <p class="cmp-done" role="status">{{ text }}</p>
          } @else {
            @switch (actions()) {
              @case ('split') {
                <button
                  type="button"
                  class="btn primary"
                  [appWrite]="busy()"
                  (click)="splitted.emit()"
                >
                  {{ t().shared.compare.split }}
                </button>
                <span class="cmp-note">{{ t().shared.compare.splitNote }}</span>
              }
              @case ('merge-or-keep') {
                <button
                  type="button"
                  class="btn primary"
                  [appWrite]="busy()"
                  (click)="merged.emit()"
                >
                  {{ t().shared.compare.merge }}
                </button>
                <button type="button" class="btn" [appWrite]="busy()" (click)="kept.emit()">
                  {{ t().shared.compare.keep }}
                </button>
                <span class="cmp-note">{{ t().shared.compare.mergeNote }}</span>
              }
              @case ('merge') {
                <button
                  type="button"
                  class="btn primary"
                  [appWrite]="busy()"
                  (click)="merged.emit()"
                >
                  {{ t().shared.compare.merge }}
                </button>
                <span class="cmp-note">{{ t().shared.compare.mergeNote }}</span>
              }
            }
          }
        </div>
        <div class="cmp-legend">
          <span
            ><span class="own">{{ t().shared.compare.marked }}</span>
            {{ t().shared.compare.onlyHere }}</span
          >
          <span
            ><span class="common">{{ t().shared.compare.grey }}</span>
            {{ t().shared.compare.inBoth }}</span
          >
          <span
            ><span class="skipped">{{ t().shared.compare.struck }}</span>
            {{ t().shared.compare.notCompared }}</span
          >
        </div>
        <div class="cmp-tabs" role="tablist" [attr.aria-label]="t().shared.compare.posting">
          @for (side of sides(); track side.key) {
            <button
              type="button"
              role="tab"
              [attr.aria-selected]="tab() === side.key"
              (click)="tab.set(side.key)"
            >
              {{ side.site.name }}, {{ side.date }}
            </button>
          }
        </div>
        <div class="cmp-body" [attr.data-show]="tab()">
          @for (side of sides(); track side.key) {
            <div class="cmp-col" [attr.data-col]="side.key">
              <div class="cmp-side">
                <app-site-badge
                  [name]="side.site.name"
                  [letter]="side.site.letter"
                  [color]="side.site.color"
                />
                <div>
                  <b class="cmp-role">{{ side.vacancy.role }}</b>
                  <span class="cmp-where"
                    >{{ side.vacancy.company ?? t().shared.hiddenEmployer }} ·
                    <app-place [location]="side.vacancy" /> · {{ side.site.name }},
                    {{ side.date }}</span
                  >
                  <span class="cmp-st"
                    ><app-pill [text]="side.status.text" [tone]="side.status.tone"
                  /></span>
                </div>
              </div>
              @if (side.parts.length > 0) {
                <div class="cmp-text">
                  @for (part of side.parts; track $index) {
                    <span
                      [class]="part.kind"
                      [appTip]="part.kind === 'skipped' ? t().shared.compare.skipped : null"
                      >{{ part.text }}</span
                    >
                  }
                </div>
              } @else {
                <p class="note">{{ t().shared.compare.noText }}</p>
              }
            </div>
          }
        </div>
      } @else if (!problem()) {
        <p class="note cmp-wait" role="status">{{ t().common.loading }}</p>
      }
    </dialog>
  `,
  styleUrl: './compare.css',
})
export class Compare {
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  /** `null` while the texts are read or could not be read. */
  readonly comparison = input.required<Comparison | null>();
  /** Why a read failed, in one sentence; `null` while none did. */
  readonly problem = input<string | null>(null);
  /** The sites by id, for the badges. */
  readonly sites = input<SiteMarks>({});
  /** Who decided last and the main numbers. */
  readonly line = input('');
  /** `null` when what may be done with the pair is not known: nothing is offered. */
  readonly actions = input<CompareActions | null>('merge');
  readonly busy = input(false);
  /** What the last action did; replaces the actions. */
  readonly done = input<string | null>(null);
  readonly merged = output();
  readonly kept = output();
  readonly splitted = output();
  readonly closed = output();
  /** Retry of the failed reads. */
  readonly retried = output();

  protected readonly tab = signal<'a' | 'b'>('a');
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly sides = computed(() => {
    const comparison = this.comparison();
    if (!comparison) return [];
    const words = this.t().shared;
    const formats = this.i18n.formats();
    return [
      { key: 'a' as const, side: comparison.vacancy },
      { key: 'b' as const, side: comparison.other },
    ].map(({ key, side }) => {
      const source = side.vacancy.sources[0]?.source ?? '';
      return {
        key,
        vacancy: side.vacancy,
        site: this.sites()[source] ?? {
          name: source || words.unknownSite,
          letter: null,
          color: null,
        },
        date: formats.dayMonth(side.vacancy.postedAt ?? side.vacancy.discoveredAt),
        status: statusPill(words, side.vacancy.status),
        parts: textParts(side),
      };
    });
  });

  constructor() {
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      if (!dialog.open) dialog.showModal?.();
    });
  }

  protected close(): void {
    const dialog = this.dialog().nativeElement;
    if (dialog.open && dialog.close) dialog.close();
    else this.closed.emit();
  }
}
