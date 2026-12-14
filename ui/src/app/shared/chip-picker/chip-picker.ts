import { Component, computed, input, output } from '@angular/core';

let next = 0;

function key(word: string): string {
  return word.trim().toLowerCase();
}

/**
 * A group of chips to choose from: buttons with `aria-pressed` in a group named by its label. A chosen chip differs
 * by colour only and takes it at once, so no chip changes its box or moves when one is chosen. Words are compared
 * without case.
 */
@Component({
  selector: 'app-chip-picker',
  template: `
    <div class="picker" [class.small]="small()" role="group" [attr.aria-labelledby]="id">
      <span class="label" [class.sr]="quiet()" [id]="id">{{ label() }}</span>
      <div class="chips">
        @for (chip of chips(); track chip.word) {
          <button
            type="button"
            class="chip"
            [class.warned]="chip.warned"
            [class.flash]="chip.flash"
            [attr.aria-pressed]="chip.chosen"
            (click)="toggled.emit(chip.word)"
          >
            {{ chip.word }}
          </button>
        }
      </div>
    </div>
  `,
  styles: `
    :host {
      display: block;
    }
    .picker {
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .picker.small {
      flex-direction: row;
      flex-wrap: wrap;
      align-items: center;
    }
    .label {
      color: var(--muted);
      font-size: var(--t-meta);
      font-weight: 500;
    }
    .chips {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .chip {
      display: inline-flex;
      align-items: center;
      min-height: 36px;
      padding: 0 12px;
      border: 1px solid var(--line-strong);
      border-radius: 999px;
      background: var(--panel);
      color: var(--text);
      font: inherit;
      font-size: var(--t-body);
      font-weight: 400;
      line-height: 20px;
      cursor: pointer;
    }
    .label.sr {
      position: absolute;
      width: 1px;
      height: 1px;
      overflow: hidden;
      clip: rect(0 0 0 0);
      white-space: nowrap;
    }
    .small .chip {
      min-height: 32px;
      font-size: var(--t-meta);
    }
    .chip:hover {
      border-color: var(--accent-line);
    }
    .chip:active {
      background: var(--panel-2);
    }
    .chip[aria-pressed='true'] {
      background: var(--accent-soft);
      border-color: var(--accent-line);
      color: var(--accent-strong);
    }
    .chip.warned {
      border-color: var(--minus);
      box-shadow: 0 0 0 2px var(--minus-soft);
    }
    .chip:focus-visible,
    .chip.flash {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    @media (max-width: 899px) {
      .chip,
      .small .chip {
        min-height: 40px;
      }
    }
  `,
})
export class ChipPicker {
  /** Names the group for the eye and for a screen reader. */
  readonly label = input.required<string>();
  readonly options = input.required<readonly string[]>();
  readonly chosen = input<readonly string[]>([]);
  /** Words drawn in amber: they clash with another list. */
  readonly warned = input<readonly string[]>([]);
  /** A word outlined for a moment: the user typed one this group already offers. */
  readonly flash = input('');
  /** 32px chips in 12px, the label on their line: inside an open rule. */
  readonly small = input(false);
  /** The label names the group for a screen reader only: a disclosure around the picker says it already. */
  readonly quiet = input(false);
  /** The word of the chip pressed; the owner of the list decides what it means. */
  readonly toggled = output<string>();

  protected readonly id = `chip-picker-${++next}`;
  protected readonly chips = computed(() => {
    const chosen = new Set(this.chosen().map(key));
    const warned = new Set(this.warned().map(key));
    const flash = key(this.flash());
    return this.options().map((word) => ({
      word,
      chosen: chosen.has(key(word)),
      warned: warned.has(key(word)),
      flash: !!flash && key(word) === flash,
    }));
  });
}
