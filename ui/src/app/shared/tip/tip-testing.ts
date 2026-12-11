/** What the bubble of an element says on hover; `null` when it opens none, such as a text that is not cut. */
export function tipOf(element: Element): string | null {
  element.dispatchEvent(new Event('mouseenter'));
  const bubble = element.ownerDocument.querySelector<HTMLElement>('.tip-bubble');
  const text = bubble && !bubble.hidden ? bubble.textContent : null;
  element.dispatchEvent(new Event('mouseleave'));
  return text;
}
