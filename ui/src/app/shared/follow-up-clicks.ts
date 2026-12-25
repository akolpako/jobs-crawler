import { DestroyRef, DOCUMENT, inject } from '@angular/core';

/**
 * A click this soon after the click that started a write, and this near it, is the rest of the same press: the
 * second click of a double click, the second tap of a double tap. The usual double-click time of a desktop, and a
 * finger's slop.
 */
export const FOLLOW_UP_MS = 500;
const FOLLOW_UP_PX = 32;

/** The mouse events of a press before its click; a default action of `mousedown` is the focus. */
const REST_OF_PRESS = ['mouseover', 'mouseenter', 'mousedown', 'mouseup'] as const;

/** Where and when a click landed, by `performance.now()`. */
interface Press {
  readonly x: number;
  readonly y: number;
  readonly at: number;
}

/**
 * A write redraws the screen at once, so a link, a menu or a button may now stand under the pointer. The second click
 * of a double click or a double tap that started a write does nothing, whatever it lands on; a click elsewhere, a
 * later one or a key (a keyboard click included) is taken as before, and a click elsewhere ends the guard (Cancel of
 * a question, then the same button again). The rest of that press does nothing either: the hover and the focus it
 * gives to what stands there now would open a bubble or a menu under the finger. Created in the injection context
 * of a screen, which calls `started()` when a write begins:
 *
 * ```ts
 * private readonly followUps = new FollowUpClicks();
 * this.writes.run(key, () => { this.followUps.started(); return send(); });
 * ```
 *
 * It listens on the whole document in the capture phase, before any control sees the click, so the button of a
 * question of the app starts a write too.
 */
export class FollowUpClicks {
  /**
   * The last click, and the one that started the last write; `null` for none or a write from a key. Fields, not
   * signals: nothing is drawn from them.
   */
  private lastClick: Press | null = null;
  private writeClick: Press | null = null;
  /** When the press now going on began, if it follows the one that started the write. */
  private followUpDownAt: number | null = null;

  constructor() {
    const document = inject(DOCUMENT);
    const click = (event: MouseEvent) => {
      // A click of the keyboard (Enter, Space) has `detail` 0 and the coordinates 0,0: it is no press, so it neither
      // starts the guard nor is swallowed by it. It leaves no click behind for a write it starts to follow.
      if (event.detail === 0) {
        this.lastClick = null;
        return;
      }
      const press = { x: event.clientX, y: event.clientY, at: performance.now() };
      if (follows(this.writeClick, press)) {
        event.preventDefault();
        event.stopImmediatePropagation();
        return;
      }
      // A click that is taken ends the guard: what follows it is no rest of the press that started the write.
      this.writeClick = null;
      this.lastClick = press;
    };
    // A press of a finger or a mouse starts with `pointerdown`; its mouse events come after it and hover and focus
    // whatever stands under it.
    const down = (event: MouseEvent) => {
      const press = { x: event.clientX, y: event.clientY, at: performance.now() };
      this.followUpDownAt = follows(this.writeClick, press) ? press.at : null;
    };
    const rest = (event: MouseEvent) => {
      const downAt = this.followUpDownAt;
      if (downAt === null || performance.now() - downAt >= FOLLOW_UP_MS) return;
      event.preventDefault();
      event.stopImmediatePropagation();
    };
    document.addEventListener('click', click, true);
    document.addEventListener('pointerdown', down, true);
    REST_OF_PRESS.forEach((type) => document.addEventListener(type, rest, true));
    inject(DestroyRef).onDestroy(() => {
      document.removeEventListener('click', click, true);
      document.removeEventListener('pointerdown', down, true);
      REST_OF_PRESS.forEach((type) => document.removeEventListener(type, rest, true));
    });
  }

  /** A write begins now: the click that started it, if a click did; a key leaves the last click long past. */
  started(): void {
    this.writeClick = soonAfter(this.lastClick, performance.now()) ? this.lastClick : null;
  }
}

/** Whether a moment comes soon enough after the press to belong to it. */
function soonAfter(first: Press | null, at: number): first is Press {
  return first !== null && at - first.at < FOLLOW_UP_MS;
}

/** Whether a press is the second of a double click or a double tap whose first is `first`. */
function follows(first: Press | null, press: Press): boolean {
  return (
    soonAfter(first, press.at) && Math.hypot(press.x - first.x, press.y - first.y) < FOLLOW_UP_PX
  );
}
