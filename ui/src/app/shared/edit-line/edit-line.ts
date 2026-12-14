import { NgTemplateOutlet } from '@angular/common';
import {
  afterRenderEffect,
  Component,
  computed,
  DOCUMENT,
  ElementRef,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { Tip } from '../tip/tip';
import { IconButton } from '../icon-button/icon-button';
import { I18n } from '../../i18n/i18n';

export type EditLineState = '' | 'changed' | 'new' | 'removed';

/** The names of the pencil and the bin of a line that has them: "Change location Zürich", "Remove location Zürich". */
export interface EditLineTools {
  readonly change: string;
  readonly remove: string;
}

/**
 * Buttons that take over from the fields of an open item: another line, an Add, a save. Leaving the fields for one of
 * them does not close the item, the button's own action does; otherwise a line that moves when its item closes
 * would lose the click.
 */
export const HANDOFF = 'data-edit-handoff';

/**
 * One item of a list read as a line of text, edited in place. The whole line is a button: a click or Enter asks to
 * open it (`edit`), and the page then sets `editing`, which shows the fields projected with `[fields]` in place of
 * the line projected with `[line]`. `Esc` asks to cancel (`cancelled`); Done and leaving the fields ask to close it with
 * the change kept (`closed`, `true` when the focus goes back to the line). A changed, new or removed item carries a bar
 * and its word; a removed one is struck through with Undo. With `tools` the line is text with a pencil, which asks to
 * open it, and a bin, which asks to remove it. The widget keeps no draft: the page does.
 */
@Component({
  selector: 'app-edit-line',
  imports: [NgTemplateOutlet, IconButton, Tip],
  template: `
    <ng-template #lineContent><ng-content select="[line]" /></ng-template>
    <div class="item" [class]="state()" [class.editing]="editing()">
      @if (editing()) {
        <div
          #box
          class="edit"
          role="group"
          [attr.aria-label]="t().shared.editLine.edit(name())"
          (keydown.escape)="escape($event)"
          (focusout)="leave($event)"
        >
          <ng-content select="[fields]" />
          <div class="bar">
            <button type="button" class="btn small" (click)="done()">
              {{ t().shared.actions.done }}
            </button>
            <span class="hint"><kbd>Esc</kbd> {{ hint() ?? t().shared.editLine.hint }}</span>
            <span class="grow"></span>
            @if (removable()) {
              <button type="button" class="btn small danger" (click)="drop()">
                {{ t().shared.actions.remove }}
              </button>
            }
          </div>
        </div>
      } @else if (readonly()) {
        <div
          class="line read-only"
          role="group"
          [attr.aria-label]="name()"
          [class.tagged]="tagged()"
          [appTip]="tip()"
          [tipReach]="!!tip()"
        >
          <ng-container *ngTemplateOutlet="lineContent" />
        </div>
        @if (fixedTag(); as tag) {
          <span class="tag"
            ><span class="word fixed-word">{{ tag }}</span></span
          >
        }
      } @else if (tools(); as names) {
        <div
          class="line with-tools"
          role="group"
          [attr.aria-label]="name()"
          [class.tagged]="tagged()"
        >
          <span class="text"><ng-container *ngTemplateOutlet="lineContent" /></span>
          @if (state() !== 'removed') {
            <span class="tools">
              <app-icon-button
                #pencil
                icon="edit"
                [label]="names.change"
                [attr.data-edit-handoff]="''"
                (click)="edit.emit()"
              />
              <app-icon-button icon="remove" [label]="names.remove" (click)="drop()" />
            </span>
          }
        </div>
        @if (word()) {
          <span class="tag">
            <span class="word" aria-hidden="true">{{ word() }}</span>
            @if (state() === 'removed') {
              <button
                #undoButton
                type="button"
                class="undo"
                [attr.aria-label]="t().shared.editLine.undoRemoving(name())"
                (click)="restore()"
              >
                {{ t().shared.actions.undo }}
              </button>
            }
          </span>
        }
      } @else {
        <button
          #line
          type="button"
          class="line"
          [class.tagged]="tagged()"
          [attr.data-edit-handoff]="''"
          [disabled]="state() === 'removed'"
          [appTip]="tip()"
          (click)="edit.emit()"
        >
          <ng-container *ngTemplateOutlet="lineContent" />
          <span class="sr-only"
            >{{ word() ? ', ' + word() : ''
            }}{{ state() === 'removed' ? '' : t().shared.editLine.editSuffix }}</span
          >
        </button>
        @if (word()) {
          <span class="tag">
            <span class="word" aria-hidden="true">{{ word() }}</span>
            @if (state() === 'removed') {
              <button
                #undoButton
                type="button"
                class="undo"
                [attr.aria-label]="t().shared.editLine.undoRemoving(name())"
                (click)="restore()"
              >
                {{ t().shared.actions.undo }}
              </button>
            }
          </span>
        }
      }
    </div>
  `,
  styles: `
    :host {
      display: block;
    }
    .item {
      position: relative;
      border-bottom: 1px solid var(--line);
    }
    :host:last-child .item {
      border-bottom: 0;
    }
    .item.changed,
    .item.new,
    .item.editing {
      box-shadow: inset 3px 0 0 var(--accent);
      background: color-mix(in srgb, var(--accent-soft) 45%, transparent);
    }
    .item.removed {
      box-shadow: inset 3px 0 0 var(--red-line);
    }
    .line {
      display: block;
      box-sizing: border-box;
      width: 100%;
      padding: 8px 14px;
      border: 0;
      background: none;
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      line-height: 1.45;
      text-align: left;
      cursor: text;
    }
    button.line:hover {
      background: var(--panel-2);
    }
    @media (max-width: 899px) {
      .line {
        min-height: 40px;
      }
    }
    button.line:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: -2px;
    }
    .line.tagged {
      padding-right: 84px;
    }
    .line.read-only {
      cursor: default;
    }
    .line.with-tools {
      display: grid;
      grid-template-columns: minmax(0, 1fr) auto;
      align-items: center;
      gap: 8px;
      padding: 4px 8px 4px 14px;
      cursor: default;
    }
    .line.with-tools.tagged {
      padding-right: 84px;
    }
    .tools {
      display: inline-flex;
      gap: 2px;
    }
    .removed .line {
      color: var(--muted);
      text-decoration: line-through;
      cursor: default;
    }
    .removed .line:disabled {
      opacity: 1;
    }
    .tag {
      position: absolute;
      top: 7px;
      right: 8px;
      display: inline-flex;
      gap: 6px;
      align-items: center;
    }
    .word {
      padding: 0 6px;
      border-radius: var(--r-s);
      background: var(--accent-soft);
      color: var(--accent-strong);
      font-size: var(--t-meta);
      font-weight: 500;
      line-height: 18px;
    }
    .removed .word {
      background: var(--red-soft);
      color: var(--red);
    }
    .fixed-word {
      border: 1px dashed var(--line-strong);
      background: var(--panel-2);
      color: var(--muted);
    }
    .undo {
      padding: 0 6px;
      border: 0;
      border-radius: var(--r-s);
      background: none;
      color: var(--accent-strong);
      font: inherit;
      font-size: var(--t-meta);
      font-weight: 500;
      cursor: pointer;
    }
    .edit {
      display: grid;
      gap: 10px;
      padding: 10px 14px 12px;
      background: var(--panel-2);
    }
    .bar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 8px;
    }
    .hint {
      color: var(--muted);
      font-size: var(--t-meta);
    }
    .grow {
      flex: 1;
    }
    .btn.small {
      padding: 4px 10px;
      font-size: var(--t-meta);
    }
    .btn.danger {
      color: var(--red);
    }
  `,
})
export class EditLine {
  protected readonly t = inject(I18n).t;
  private readonly document = inject(DOCUMENT);

  /** What the item is called, for screen readers: "Edit Language", "Undo removing Language". */
  readonly name = input.required<string>();
  readonly state = input<EditLineState>('');
  /** Whether the fields are shown in place of the line; the page owns it. */
  readonly editing = input(false);
  /** Whether the fields offer Remove. */
  readonly removable = input(true);
  /** A line that cannot be opened: built in, or read only. */
  readonly readonly = input(false);
  /** The word on a read-only line, such as "built in"; none when `null`. */
  readonly fixedTag = input<string | null>(null);
  /** Keeps room for a word on the right even without one, so lines of a table keep their columns. */
  readonly reserveTag = input(false);
  /** The pencil and the bin of a line read as text; without them the whole line is the button that opens it. */
  readonly tools = input<EditLineTools | null>(null);
  /** The bubble of a line that opens or reads as a whole, such as what passes a rule; none when `null`. */
  readonly tip = input<string | null>(null);
  /** What `Esc` and leaving do, after the key; the usual words of a draft when absent. */
  readonly hint = input<string>();

  /** The user asks to open the item. */
  readonly edit = output<void>();
  /** Done or leaving: keep the change and show the line; `true` when the focus goes back to it. */
  readonly closed = output<boolean>();
  /** `Esc`: drop the change of this item since it opened. */
  readonly cancelled = output<void>();
  /** Remove in the fields. */
  readonly remove = output<void>();
  /** Undo on a removed item. */
  readonly undo = output<void>();

  private readonly box = viewChild<ElementRef<HTMLElement>>('box');
  private readonly line = viewChild<ElementRef<HTMLButtonElement>>('line');
  private readonly undoButton = viewChild<ElementRef<HTMLButtonElement>>('undoButton');
  private readonly pencil = viewChild('pencil', { read: ElementRef<HTMLElement> });
  /** Set when the user's action should put the focus back on this item once it renders again. */
  private returnFocus = false;

  protected readonly word = computed(() => {
    const state = this.state();
    return state === '' ? '' : this.t().shared.editLine[state];
  });
  protected readonly tagged = computed(
    () => this.reserveTag() || this.word() !== '' || this.fixedTag() !== null,
  );

  constructor() {
    afterRenderEffect(() => {
      const box = this.box()?.nativeElement;
      if (box) {
        if (!box.contains(this.document.activeElement)) {
          const field = box.querySelector<HTMLInputElement | HTMLTextAreaElement>(
            'input, textarea, select',
          );
          field?.focus();
          if (field instanceof HTMLInputElement) field.select();
        }
        return;
      }
      const target =
        this.undoButton()?.nativeElement ??
        this.line()?.nativeElement ??
        this.pencil()?.nativeElement.querySelector('button');
      if (this.returnFocus && target) {
        this.returnFocus = false;
        target.focus();
      }
    });
  }

  protected done(): void {
    this.returnFocus = true;
    this.closed.emit(true);
  }

  protected escape(event: Event): void {
    event.preventDefault();
    event.stopPropagation();
    this.returnFocus = true;
    this.cancelled.emit();
  }

  protected drop(): void {
    this.returnFocus = true;
    this.remove.emit();
  }

  protected restore(): void {
    this.returnFocus = true;
    this.undo.emit();
  }

  /**
   * Leaving the fields closes the item, unless the focus goes to a button that takes over ({@link HANDOFF}). The
   * check waits a tick: a click inside the fields moves the focus through the body.
   */
  protected leave(event: FocusEvent): void {
    const box = event.currentTarget as HTMLElement;
    const next = event.relatedTarget;
    if (next instanceof Element && (box.contains(next) || next.closest(`[${HANDOFF}]`))) return;
    setTimeout(() => {
      if (this.editing() && !box.contains(this.document.activeElement)) this.closed.emit(false);
    });
  }
}
