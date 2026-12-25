import { afterNextRender, DestroyRef, DOCUMENT, ElementRef, inject, Signal } from '@angular/core';

/** Opens the dialog of a component as a modal one, and gives the focus back to where it was when the component goes. */
export function modal(dialog: Signal<ElementRef<HTMLDialogElement>>): void {
  const before = inject(DOCUMENT).activeElement;
  afterNextRender(() => {
    const element = dialog().nativeElement;
    // jsdom has no modal dialogs; the attribute shows it there all the same.
    if (typeof element.showModal === 'function') element.showModal();
    else element.setAttribute('open', '');
  });
  inject(DestroyRef).onDestroy(() => {
    if (before instanceof HTMLElement && before.isConnected) before.focus();
  });
}
