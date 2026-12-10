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
    expect(chip.querySelector('.tip')?.textContent).toBe('The office mode is not stated');
    expect(chip.querySelector('.tip')?.getAttribute('aria-hidden')).toBe('true');
    expect([...chip.querySelectorAll('.sr-only')].map((part) => part.textContent)).toEqual([
      'Unclear: ',
      '. The office mode is not stated',
    ]);
    expect(chip.title).toBe('');
  });

  it('is a button that says what it does when it has an action', () => {
    const fixture = TestBed.createComponent(Chip);
    fixture.componentRef.setInput('text', 'Consulting');
    fixture.componentRef.setInput('kind', 'minus');
    fixture.componentRef.setInput('action', 'Show in the text');
    let pressed = 0;
    fixture.componentInstance.pressed.subscribe(() => pressed++);
    fixture.detectChanges();

    const button: HTMLButtonElement = fixture.nativeElement.querySelector('button.chip.minus');
    expect(button.title).toBe('Show in the text');
    expect(button.textContent?.trim()).toBe('Minus: Consulting. Show in the text');
    button.click();
    expect(pressed).toBe(1);
  });

  it.each([
    ['reaching past the right edge moves back inside', { left: 206, right: 440 }, '-58px'],
    ['wider than the room to the left stops at the left edge', { left: 40, right: 440 }, '-32px'],
    ['reaching past the left edge moves right', { left: -12, right: 180 }, '20px'],
    ['inside the window stays where it is', { left: 100, right: 300 }, '0px'],
  ] as const)('keeps its bubble in a 390px window: one %s', (_, box, left) => {
    vi.spyOn(document.documentElement, 'clientWidth', 'get').mockReturnValue(390);
    const fixture = TestBed.createComponent(Chip);
    fixture.componentRef.setInput('text', 'Office');
    fixture.componentRef.setInput('kind', 'mark');
    fixture.componentRef.setInput('hint', 'The office mode is not stated');
    fixture.detectChanges();
    const chip: HTMLElement = fixture.nativeElement.querySelector('.chip');
    const bubble: HTMLElement = fixture.nativeElement.querySelector('.tip');
    vi.spyOn(bubble, 'getBoundingClientRect').mockReturnValue(box as DOMRect);

    chip.dispatchEvent(new Event('focus'));
    fixture.detectChanges();

    expect(bubble.style.left).toBe(left);
  });

  it('is plain text without an action or a hint', () => {
    const chip = render('Consulting', 'minus');

    expect(chip.tagName).toBe('SPAN');
    expect(chip.querySelector('.tip')).toBeNull();
  });
});
