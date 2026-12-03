/**
 * Keys typed into a field, with a modifier, or inside an open question (`app-confirm`) are not the screen's: its
 * shortcuts ignore them.
 */
export function ignoredKey(event: KeyboardEvent): boolean {
  if (event.altKey || event.ctrlKey || event.metaKey || event.defaultPrevented) return true;
  const target = event.target;
  return (
    target instanceof HTMLElement &&
    (target.isContentEditable ||
      ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName) ||
      target.closest('dialog[open]') !== null)
  );
}
