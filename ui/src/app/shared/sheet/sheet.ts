import { Component, computed, contentChild, inject, input } from '@angular/core';
import { I18n } from '../../i18n/i18n';
import { HelpState } from '../help/help-state';
import { KeyHints } from '../key-hints/key-hints';

/**
 * The surface of a screen: from 1180px a region of the page parted by hairlines on top and left, under it a card
 * on the app background. `split`: a list of 430px (`[list]`) and a reading pane (`[pane]`) that scroll on their
 * own; under 1180px the pane is hidden, or put under the list with `stackPane`; with `early` the two columns stay
 * from 900px, the list narrower. `wide`: a table and a details pane of 380px, or of `--pane-width` set by the page.
 * `one`: one scrolling column. Key hints go in `[keys]`.
 */
@Component({
  selector: 'app-sheet',
  template: `
    <div
      class="sheet"
      [class]="variant()"
      [class.early]="early()"
      [class.keys-off]="keysOff()"
      [class.empty-pane-hidden]="emptyPaneHidden()"
      [class.no-pane]="noPane()"
    >
      @if (variant() === 'one') {
        <ng-content />
      } @else {
        <div class="listcol"><ng-content select="[list]" /></div>
        <section
          class="pane"
          [class.stack]="stackPane()"
          [attr.aria-label]="paneLabel() ?? t().shared.sheet.pane"
        >
          <ng-content select="[pane]" />
        </section>
      }
      <div class="keys"><ng-content select="[keys]" /></div>
    </div>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
      padding: 0 8px 8px 0;
    }
    /* Scroll containers hold their absolutely placed children (such as .sr-only labels): without a containing block
       inside them, those children stretch the document and the whole shell scrolls away. */
    .sheet,
    .listcol,
    .pane {
      position: relative;
    }
    .sheet {
      min-height: calc(100vh - var(--top) - 8px);
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      background: var(--panel);
    }
    .listcol {
      padding: 24px 16px 16px;
    }
    .pane {
      display: none;
    }
    .pane.stack {
      display: block;
      padding: 20px 16px;
      border-top: 1px solid var(--line);
    }
    @media (max-width: 1179px) {
      .empty-pane-hidden:not(.early) .pane.stack:has(> [pane]:empty) {
        display: none;
      }
    }
    .keys:empty,
    .no-pane .pane,
    .no-pane .keys {
      display: none !important;
    }
    /* The "Keys" button of a hidden strip sits in the bottom right corner: the end of the scroll stays clear of it.
       The strip and its button are there only from 1180px and with a mouse. */
    @media (min-width: 1180px) and (hover: hover) {
      .keys-off .pane,
      .keys-off .pane.stack {
        padding-bottom: 56px;
      }
    }
    .one {
      overflow-y: auto;
      padding: 24px 28px 32px;
    }
    @media (min-width: 900px) and (max-width: 1179px) {
      .split.early {
        display: grid;
        grid-template-columns: minmax(260px, 2fr) minmax(0, 3fr);
        grid-template-rows: minmax(0, 1fr) auto;
        height: calc(100vh - var(--top) - 8px - var(--above-sheet, 0px));
        overflow: hidden;
      }
      .early .listcol {
        overflow-y: auto;
        border-right: 1px solid var(--line);
      }
      .early .pane {
        display: block;
        overflow-y: auto;
        padding: 24px 20px 28px;
        border-top: 0;
      }
      .early .keys {
        grid-column: 1 / -1;
      }
    }
    @media (min-width: 1180px) {
      .split,
      .wide {
        display: grid;
        grid-template-columns: 430px minmax(0, 1fr);
        grid-template-rows: minmax(0, 1fr) auto;
        height: calc(100vh - var(--top));
        overflow: hidden;
      }
      .wide {
        grid-template-columns: minmax(0, 1fr) var(--pane-width, 380px);
      }
      .split.no-pane {
        grid-template-columns: minmax(0, 1fr);
      }
      .no-pane .listcol {
        border-right: 0;
      }
      .listcol {
        overflow-y: auto;
        border-right: 1px solid var(--line);
      }
      .pane,
      .pane.stack {
        display: block;
        overflow-y: auto;
        padding: 28px 36px 32px;
        border-top: 0;
      }
      .wide .pane {
        padding: 24px 24px 28px;
      }
      .keys {
        grid-column: 1 / -1;
      }
      .one {
        height: calc(100vh - var(--top));
      }
      :host {
        padding: 0;
      }
      .sheet {
        min-height: calc(100vh - var(--top));
        border: 0;
        border-top: 1px solid var(--line);
        border-left: 1px solid var(--line);
        border-radius: 0;
      }
      :host-context(.no-top) .sheet {
        border-top: 0;
      }
    }
    @media (max-width: 899px) {
      :host {
        padding: 0 8px 8px;
      }
      .one {
        padding: 16px;
      }
    }
  `,
})
export class Sheet {
  protected readonly t = inject(I18n).t;
  readonly variant = input<'split' | 'one' | 'wide'>('one');
  /** Under 1180px the pane goes under the list instead of hiding, for a list whose rows do not expand. */
  readonly stackPane = input(false);
  /** A pane under the list shows only when it has something: an empty one would move down as the list arrives. */
  readonly emptyPaneHidden = input(false);
  /** Nothing to show beside the list, such as an empty list: the list takes the width and there is no pane. */
  readonly noPane = input(false);
  /** Two columns, list and pane, from 900px rather than 1180px (Review: decided by the user 19 Nov 2026). */
  readonly early = input(false);
  /** Name of the reading pane for screen readers. */
  readonly paneLabel = input<string>();
  private readonly help = inject(HelpState);
  private readonly keys = contentChild(KeyHints);
  protected readonly keysOff = computed(() => this.keys() !== undefined && !this.help.keysShown());
}
