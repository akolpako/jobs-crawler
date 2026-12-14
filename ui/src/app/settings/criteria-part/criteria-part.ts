import { Component, ElementRef, input, output, viewChild } from '@angular/core';
import { Tip } from '../../shared/tip/tip';

/**
 * A part of the criteria: a bordered card with a tinted head that holds the title, a hint and, when `addLabel` is
 * set, one "+ Add" button. `titleTip` is the bubble of the title. The items are projected under the head; `[head-extra]` goes under the head before them.
 */
@Component({
  selector: 'app-criteria-part',
  imports: [Tip],
  template: `
    <section class="part" [attr.aria-label]="title()">
      <div class="head">
        <h3 [appTip]="titleTip()" [tipReach]="!!titleTip()">{{ title() }}</h3>
        @if (hint()) {
          <small>{{ hint() }}</small>
        }
        <span class="grow"></span>
        @if (addLabel(); as add) {
          <button #addButton type="button" class="add" data-edit-handoff (click)="added.emit()">
            + {{ add }}
          </button>
        }
      </div>
      <ng-content select="[head-extra]" />
      <div class="items"><ng-content /></div>
    </section>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
    }
    .part {
      border: 1px solid var(--line);
      border-radius: var(--r-l);
      overflow: hidden;
      background: var(--panel);
    }
    .head {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 8px;
      padding: 10px 14px;
      border-bottom: 1px solid var(--line);
      background: var(--panel-2);
    }
    h3 {
      margin: 0;
      font-size: var(--t-body);
      font-weight: 500;
    }
    small {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .grow {
      flex: 1;
    }
    .add {
      padding: 2px 8px;
      border: 0;
      border-radius: var(--r-m);
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      font-weight: 500;
      cursor: pointer;
      white-space: nowrap;
    }
    .add:hover {
      background: var(--nav-active);
    }
    @media (max-width: 899px) {
      .add {
        min-height: 40px;
      }
    }
  `,
})
export class CriteriaPart {
  readonly title = input.required<string>();
  readonly hint = input('');
  /** The bubble of the title, such as how the weights make a score; none when empty. */
  readonly titleTip = input<string | null>(null);
  /** The text of the Add button after "+"; no button when empty. */
  readonly addLabel = input('');

  readonly added = output<void>();

  private readonly addButton = viewChild<ElementRef<HTMLButtonElement>>('addButton');

  /** Puts the focus on Add, for when the item that had it is gone. */
  focusAdd(): void {
    this.addButton()?.nativeElement.focus();
  }
}
