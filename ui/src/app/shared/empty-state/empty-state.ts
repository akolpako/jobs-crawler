import { Component, input, output } from '@angular/core';
import { WriteControl } from '../writes';

/**
 * A list with nothing in it, optionally with a way on and a second, quieter button. `done` (a tick) says the list was
 * worked through; `empty` (an inbox) says nothing came into it yet.
 */
@Component({
  selector: 'app-empty-state',
  imports: [WriteControl],
  template: `
    <div class="clear">
      <span class="tick" [class.empty]="kind() === 'empty'" aria-hidden="true"
        ><svg class="i" viewBox="0 0 24 24">
          <path [attr.d]="kind() === 'empty' ? inbox : tick" /></svg
      ></span>
      <h3>{{ title() }}</h3>
      @if (text(); as body) {
        <p>{{ body }}</p>
      }
      @if (actionLabel(); as label) {
        <button type="button" class="btn primary" (click)="action.emit()">{{ label }}</button>
      }
      @if (secondaryLabel(); as label) {
        <button
          type="button"
          class="btn secondary"
          [appWrite]="secondaryBusy()"
          (click)="secondary.emit()"
        >
          {{ label }}
        </button>
      }
    </div>
  `,
  styles: `
    .clear {
      padding: 56px 24px;
      text-align: center;
      border: 1px dashed var(--line-strong);
      border-radius: var(--r-l);
    }
    .tick {
      display: inline-grid;
      place-items: center;
      width: 52px;
      height: 52px;
      border-radius: var(--r-l);
      background: var(--panel-2);
      color: var(--text);
    }
    .tick.empty {
      background: var(--panel-2);
      color: var(--muted);
    }
    .tick svg {
      width: 26px;
      height: 26px;
      stroke-width: 2.25;
    }
    h3 {
      margin: 14px 0 4px;
      font-size: var(--t-head);
      font-weight: 500;
    }
    p {
      margin: 0 0 18px;
      color: var(--muted);
    }
    .secondary {
      display: block;
      max-width: 100%;
      margin: 10px auto 0;
      overflow: hidden;
      white-space: nowrap;
      text-overflow: ellipsis;
    }
  `,
})
export class EmptyState {
  readonly title = input.required<string>();
  readonly text = input<string>();
  /** The button; none when absent. */
  readonly actionLabel = input<string>();
  readonly action = output();
  /** The second button; none when absent. */
  readonly secondaryLabel = input<string>();
  readonly secondary = output();
  /** The second button sends a request that is in flight: it takes no press. */
  readonly secondaryBusy = input(false);
  readonly kind = input<'done' | 'empty'>('done');

  protected readonly tick = 'M20 6 9 17l-5-5';
  protected readonly inbox =
    'M22 12h-6l-2 3h-4l-2-3H2 M5.5 5h13L22 12v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-6Z';
}
