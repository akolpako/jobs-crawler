import { DestroyRef, Directive, ElementRef, inject, input, Service, signal } from '@angular/core';

/**
 * Protection of write controls (a button, key shortcut, switch or radio that sends a request which changes data or
 * starts a run) against a repeated press. A screen uses three things:
 *
 * ```ts
 * protected readonly writes = inject(Writes);
 * // A key names the target of the request: 'vacancy:17', 'source:jobs-ch', 'cv'.
 * accept(id: string) { return this.writes.run(`proposal:${id}`, () => this.api.accept(id)); }
 * ```
 * ```html
 * <button type="button" class="btn" [appWrite]="writes.has('proposal:' + id)" (click)="accept(id)">
 * ```
 * ```ts
 * onKey(event: KeyboardEvent) { if (ignoredKey(event) || heldKey(event)) return; ... }
 * ```
 *
 * `run` wraps everything of one action, a question before it included. A busy control is never `disabled`, which
 * would drop its focus. A signal form binds `[appWrite]="form().submitting()"` and needs no `run`.
 */
@Service()
export class Writes {
  // In the root: a pane drawn anew while its request runs still finds its target busy.
  private readonly inFlight = signal<ReadonlySet<string>>(new Set());

  has(key: string): boolean {
    return this.inFlight().has(key);
  }

  /**
   * Runs the action unless one of the same key runs already, then does nothing. The key is released when the action
   * ends, however it ends; no time limit releases it.
   */
  async run(key: string, action: () => unknown): Promise<void> {
    if (this.has(key)) return;
    this.inFlight.update((keys) => new Set(keys).add(key));
    try {
      await action();
    } finally {
      this.inFlight.update((keys) => new Set([...keys].filter((other) => other !== key)));
    }
  }
}

/**
 * Marks a write control; the value says whether its target is busy. A busy control gets `aria-disabled` and
 * `aria-busy` and takes no activation. Busy or not, it ignores the second click of a double click, which may land on
 * a button that took the place of the first one, and Enter or Space that repeat while held. A click on the label of
 * a radio or a switch counts as a click on it.
 */
@Directive({
  selector: '[appWrite]',
  host: {
    '[attr.aria-disabled]': "busy() || inactive() ? 'true' : null",
    '[attr.aria-busy]': "busy() ? 'true' : null",
  },
})
export class WriteControl {
  /** A bare `appWrite` is a control that is never busy. */
  readonly busy = input(false, {
    alias: 'appWrite',
    transform: (value: boolean | '') => value === true,
  });

  /**
   * The control is inactive for a reason of its own (it waits for something), not because a request runs: it says
   * `aria-disabled` but takes its click, as it may answer with the reason.
   */
  readonly inactive = input(false, { alias: 'appWriteInactive' });

  constructor() {
    const control = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    const area = control.closest('label') ?? control;
    const click = (event: MouseEvent) => {
      // A click of the keyboard has detail 0, a first click of the mouse 1.
      if (this.busy() || event.detail > 1) swallow(event);
    };
    const key = (event: KeyboardEvent) => {
      if (event.repeat && (event.key === 'Enter' || event.key === ' ')) swallow(event);
    };
    // Capture: before the listeners of the screen on the same element.
    area.addEventListener('click', click, true);
    area.addEventListener('keydown', key, true);
    inject(DestroyRef).onDestroy(() => {
      area.removeEventListener('click', click, true);
      area.removeEventListener('keydown', key, true);
    });
  }
}

/** Without the default action too: a form is not submitted, a radio or a switch does not change. */
function swallow(event: Event): void {
  event.preventDefault();
  event.stopImmediatePropagation();
}

const MOVING_KEYS: readonly string[] = [
  'j',
  'k',
  'ArrowUp',
  'ArrowDown',
  'ArrowLeft',
  'ArrowRight',
  'Home',
  'End',
  'PageUp',
  'PageDown',
];

/**
 * A held key is one press: `true` for a repeated keydown that a shortcut must ignore. The keys of `mayRepeat` move
 * through a screen and keep repeating.
 */
export function heldKey(event: KeyboardEvent, mayRepeat: readonly string[] = MOVING_KEYS): boolean {
  return event.repeat && !mayRepeat.includes(event.key);
}
