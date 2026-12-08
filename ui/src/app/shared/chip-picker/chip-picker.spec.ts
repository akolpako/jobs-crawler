import { TestBed } from '@angular/core/testing';
import { ChipPicker } from './chip-picker';

describe('ChipPicker', () => {
  function render(chosen: string[], warned: string[] = []) {
    const fixture = TestBed.createComponent(ChipPicker);
    fixture.componentRef.setInput('label', 'Role');
    fixture.componentRef.setInput('options', ['developer', 'QA engineer']);
    fixture.componentRef.setInput('chosen', chosen);
    fixture.componentRef.setInput('warned', warned);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return { fixture, element, chips: [...element.querySelectorAll('button')] };
  }

  it('is a group named by its label with a pressed chip per chosen word, in any case', () => {
    const { element, chips } = render(['qa ENGINEER']);

    const group = element.querySelector('[role=group]')!;
    expect(element.querySelector(`#${group.getAttribute('aria-labelledby')}`)?.textContent).toBe(
      'Role',
    );
    expect(chips.map((c) => c.getAttribute('aria-pressed'))).toEqual(['false', 'true']);
  });

  it('emits the word of the chip pressed and leaves the choice to its owner', () => {
    const { fixture, chips } = render([]);
    const pressed: string[] = [];
    fixture.componentInstance.toggled.subscribe((w) => pressed.push(w));

    chips[0].click();

    expect(pressed).toEqual(['developer']);
    expect(chips[0].getAttribute('aria-pressed')).toBe('false');
  });

  it('draws a word that clashes with another list in amber', () => {
    const { chips } = render(['developer'], ['Developer']);

    expect(chips.map((c) => c.classList.contains('warned'))).toEqual([true, false]);
  });
});
