import {
  afterRenderEffect,
  booleanAttribute,
  computed,
  Directive,
  effect,
  ElementRef,
  inject,
  input,
  OnDestroy,
  untracked,
} from '@angular/core';
import { TipBubble } from './tip-bubble';

/**
 * The bubble of an element: it opens on hover, on keyboard focus and on a tap, and its text is the description of the
 * element for a screen reader (`aria-description`), so the fact never rests on a native `title`. An open bubble follows
 * its text and closes when there is none.
 *
 * `tipReach` puts a plain element into the Tab order, so the keyboard opens its bubble too. `tipCut` shows the bubble
 * only while the text of the element, or of its part the selector names, is cut; the text is then the element's own and
 * no description is added.
 */
@Directive({
  selector: '[appTip]',
  host: {
    '[attr.aria-description]': 'description()',
    '[class.tip-reach]': 'tipReach()',
    '(mouseenter)': 'open()',
    '(mouseleave)': 'leave()',
    '(focusin)': 'open()',
    '(focusout)': 'bubble.hide(host)',
    '(click)': 'tap()',
  },
})
export class Tip implements OnDestroy {
  protected readonly bubble = inject(TipBubble);
  protected readonly host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  /** The text of the bubble; no bubble when empty or `null`. */
  readonly appTip = input<string | null | undefined>();
  readonly tipReach = input(false, { transform: booleanAttribute });
  /** `''` for the element itself, a selector for a part of it; none to show the bubble always. */
  readonly tipCut = input<string | undefined>(undefined);
  /** The element says the text to a reader already, such as the hidden word of an icon: no description. */
  readonly tipSilent = input(false, { transform: booleanAttribute });

  /** Whether this directive put the element into the Tab order, so it takes back only its own tabindex. */
  private reached = false;

  constructor() {
    effect(() => {
      const reach = this.tipReach();
      if (reach && !this.host.hasAttribute('tabindex')) {
        this.host.setAttribute('tabindex', '0');
        this.reached = true;
      } else if (!reach && this.reached) {
        this.host.removeAttribute('tabindex');
        this.reached = false;
      }
    });
    afterRenderEffect(() => {
      this.appTip();
      untracked(() => {
        if (this.bubble.openFor === this.host) this.open();
      });
    });
  }

  protected readonly description = computed(() => {
    const text = this.appTip();
    return text && this.tipCut() === undefined && !this.tipSilent() ? text : null;
  });

  protected open(): void {
    const text = this.appTip();
    if (!text || !this.cut()) {
      this.bubble.hide(this.host);
      return;
    }
    this.bubble.show(this.host, text);
  }

  protected leave(): void {
    if (!this.host.contains(this.host.ownerDocument.activeElement)) this.bubble.hide(this.host);
  }

  /** A tap may open a row under the finger: the bubble follows its element once the row has moved. */
  protected tap(): void {
    this.open();
    setTimeout(() => this.bubble.place(), 250);
  }

  ngOnDestroy(): void {
    this.bubble.hide(this.host);
  }

  private cut(): boolean {
    const selector = this.tipCut();
    if (selector === undefined) return true;
    const part = (selector && this.host.querySelector<HTMLElement>(selector)) || this.host;
    return part.scrollWidth > part.clientWidth + 1 || part.scrollHeight > part.clientHeight + 1;
  }
}
