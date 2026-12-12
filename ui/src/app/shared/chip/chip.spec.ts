import { TestBed } from '@angular/core/testing';
import { Chip, ChipKind } from './chip';

describe('Chip', () => {
  function render(text: string, kind: ChipKind, hint?: string): HTMLElement {
    const fixture = TestBed.createComponent(Chip);
    fixture.componentRef.setInput('text', text);
    fixture.componentRef.setInput('kind', kind);
    if (hint !== undefined) fixture.componentRef.setInput('hint', hint);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('.chip');
  }

  it.each([
    ['plus', 'Plus: '],
    ['minus', 'Minus: '],
    ['mark', 'Unclear: '],
    ['system', 'Note: '],
  ] as const)('shows a %s and names it for readers', (kind: ChipKind, prefix) => {
    const chip = render('Stack: Java, Spring', kind);

    expect(chip.classList).toContain(kind);
    expect(chip.textContent).toBe(prefix + 'Stack: Java, Spring');
    expect(chip.getAttribute('tabindex')).toBeNull();
  });

  it('explains a mark in a bubble that a keyboard reaches, and tells readers the same', () => {
    const chip = render('Office', 'mark', 'The office mode is not stated');

    expect(chip.getAttribute('tabindex')).toBe('0');
    expect(chip.getAttribute('aria-description')).toBe('The office mode is not stated');
    expect(chip.textContent).toBe('Unclear: Office');
    expect(chip.title).toBe('');
  });

  it('is a button that says what it does when it has an action, the rule in its bubble', () => {
    const fixture = TestBed.createComponent(Chip);
    fixture.componentRef.setInput('text', 'Consulting');
    fixture.componentRef.setInput('kind', 'minus');
    fixture.componentRef.setInput('hint', 'Company type: a consultancy or a body lease');
    fixture.componentRef.setInput('action', 'Show in the text');
    let pressed = 0;
    fixture.componentInstance.pressed.subscribe(() => pressed++);
    fixture.detectChanges();

    const button: HTMLButtonElement = fixture.nativeElement.querySelector('button.chip.minus');
    expect(button.title).toBe('');
    expect(button.getAttribute('aria-description')).toBe(
      'Company type: a consultancy or a body lease · Show in the text',
    );
    expect(button.textContent?.trim()).toBe('Minus: Consulting. Show in the text');
    button.click();
    expect(pressed).toBe(1);
  });

  describe('pressed by a finger', () => {
    function renderAction(hint?: string) {
      const fixture = TestBed.createComponent(Chip);
      fixture.componentRef.setInput('text', 'Client placements');
      fixture.componentRef.setInput('kind', 'minus');
      if (hint !== undefined) fixture.componentRef.setInput('hint', hint);
      fixture.componentRef.setInput('action', 'Show in the text');
      const presses: number[] = [];
      fixture.componentInstance.pressed.subscribe(() => presses.push(presses.length + 1));
      fixture.detectChanges();
      const button: HTMLButtonElement = fixture.nativeElement.querySelector('button.chip');
      return { button, presses };
    }

    function tap(button: HTMLElement, pointerType = 'touch'): void {
      button.dispatchEvent(
        Object.assign(new MouseEvent('pointerdown', { bubbles: true }), { pointerType }),
      );
      button.click();
    }

    it('opens the bubble of the rule on the first tap and acts on a tap while it is open', () => {
      const { button, presses } = renderAction('Company type: a consultancy or a body lease');

      tap(button);
      expect(presses).toEqual([]);
      tap(button);
      expect(presses).toEqual([1]);
    });

    it('acts at once on a chip without a rule to read', () => {
      const { button, presses } = renderAction();

      tap(button);
      expect(presses).toEqual([1]);
    });

    it('acts on Enter after a touch that became a scroll', () => {
      const { button, presses } = renderAction('Company type: a consultancy or a body lease');
      button.dispatchEvent(
        Object.assign(new MouseEvent('pointerdown', { bubbles: true }), { pointerType: 'touch' }),
      );
      button.dispatchEvent(new MouseEvent('pointercancel', { bubbles: true }));

      button.click();

      expect(presses).toEqual([1]);
    });

    it('acts at once under a mouse', () => {
      const { button, presses } = renderAction('Company type: a consultancy or a body lease');

      tap(button, 'mouse');
      expect(presses).toEqual([1]);
    });
  });

  it('is plain text without an action or a hint', () => {
    const chip = render('Consulting', 'minus');

    expect(chip.tagName).toBe('SPAN');
    expect(chip.getAttribute('aria-description')).toBeNull();
  });
});
