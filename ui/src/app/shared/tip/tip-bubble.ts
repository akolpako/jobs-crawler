import { DestroyRef, DOCUMENT, inject, Service } from '@angular/core';

/** The room the bubble keeps to each edge of the window, in px. */
export const EDGE = 8;
/** The gap between the bubble and its element, in px. */
const GAP = 6;

/**
 * The one bubble of the app, a popover in the top layer: it stands above menus and dialogs. It opens over its element,
 * or under it when there is no room above, and stays {@link EDGE}px inside the window. Esc, a scroll and a resize
 * close it; only the bubble of an element the keyboard has reached follows a scroll while that element is in view.
 */
@Service()
export class TipBubble {
  private readonly document = inject(DOCUMENT);
  private bubble: HTMLElement | null = null;
  private owner: HTMLElement | null = null;

  constructor() {
    const view = this.document.defaultView;
    const escape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') this.hide();
    };
    const close = () => this.hide();
    // A Tab to an element out of view scrolls the page right after the focus has opened the bubble.
    const scrolled = () => {
      if (this.owner !== null && reachedByKeyboard(this.owner)) this.place();
      else this.hide();
    };
    this.document.addEventListener('keydown', escape);
    this.document.addEventListener('scroll', scrolled, true);
    view?.addEventListener('resize', close);
    inject(DestroyRef).onDestroy(() => {
      this.document.removeEventListener('keydown', escape);
      this.document.removeEventListener('scroll', scrolled, true);
      view?.removeEventListener('resize', close);
      this.bubble?.remove();
    });
  }

  /** The element whose bubble is open; `null` when none is. */
  get openFor(): HTMLElement | null {
    return this.owner;
  }

  show(owner: HTMLElement, text: string): void {
    const bubble = this.element();
    this.owner = owner;
    bubble.textContent = text;
    // Shown again, it goes to the top of the top layer, above a dialog opened since.
    if (isOpen(bubble)) bubble.hidePopover?.();
    bubble.showPopover?.();
    bubble.hidden = false;
    this.place();
  }

  /** Closes the bubble; with `owner`, only when it is that element's. */
  hide(owner?: HTMLElement): void {
    if (owner !== undefined && owner !== this.owner) return;
    this.owner = null;
    const bubble = this.bubble;
    if (bubble === null) return;
    if (isOpen(bubble)) bubble.hidePopover?.();
    bubble.hidden = true;
  }

  /** Places the bubble at its element again, after a tap opened a row under the finger. */
  place(): void {
    const owner = this.owner;
    const bubble = this.bubble;
    if (owner === null || bubble === null) return;
    if (!owner.isConnected) {
      this.hide();
      return;
    }
    const view = this.document.defaultView;
    const width = view?.innerWidth ?? 0;
    const height = view?.innerHeight ?? 0;
    const at = owner.getBoundingClientRect();
    const w = bubble.offsetWidth;
    const h = bubble.offsetHeight;
    const left = Math.max(EDGE, Math.min(at.left, width - w - EDGE));
    const above = at.top - h - GAP;
    const top = above < EDGE ? Math.min(at.bottom + GAP, height - h - EDGE) : above;
    bubble.style.left = `${left}px`;
    bubble.style.top = `${top}px`;
  }

  private element(): HTMLElement {
    if (this.bubble !== null) return this.bubble;
    const bubble = this.document.createElement('div');
    bubble.className = 'tip-bubble';
    bubble.setAttribute('role', 'tooltip');
    // Its text is the description of its element already; a reader must not hear it a second time.
    bubble.setAttribute('aria-hidden', 'true');
    bubble.setAttribute('popover', 'manual');
    bubble.hidden = true;
    this.document.body.append(bubble);
    this.bubble = bubble;
    return bubble;
  }
}

/** Whether the element has the focus the keyboard gave it and at least a part of it is in the window. */
function reachedByKeyboard(owner: HTMLElement): boolean {
  const active = owner.ownerDocument.activeElement;
  if (!active || !owner.contains(active)) return false;
  try {
    if (!active.matches(':focus-visible')) return false;
  } catch {
    return false;
  }
  const at = owner.getBoundingClientRect();
  return at.bottom > 0 && at.top < (owner.ownerDocument.defaultView?.innerHeight ?? 0);
}

function isOpen(bubble: HTMLElement): boolean {
  try {
    return bubble.matches(':popover-open');
  } catch {
    return false;
  }
}
