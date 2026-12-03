import { TestBed } from '@angular/core/testing';
import { RatingWhy } from './rating-why';

describe('RatingWhy', () => {
  function render(inputs: Record<string, unknown>) {
    const fixture = TestBed.createComponent(RatingWhy);
    for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
    fixture.detectChanges();
    return fixture;
  }

  it('shows the title, the score with its breakdown, the chips and the summary', () => {
    const element: HTMLElement = render({
      title: 'Yellow band',
      note: 'Evaluated 18 Nov.',
      score: 58,
      band: 'yellow',
      breakdown: '+3 Stack, −2 Commute = 1, 58/100',
      chips: [
        { kind: 'plus', text: 'Stack' },
        { kind: 'minus', text: 'Commute', n: 3 },
        { kind: 'flag', text: 'Language unclear' },
      ],
      summary: 'Customer data platform.',
    }).nativeElement;

    expect(element.querySelector('h4')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Yellow band Evaluated 18 Nov.',
    );
    expect(element.querySelector('app-score')?.textContent?.trim()).toBe('58');
    expect(element.querySelector('.breakdown > span')?.textContent).toBe(
      '+3 Stack, −2 Commute = 1, 58/100',
    );
    expect(element.querySelectorAll('app-chip')).toHaveLength(3);
    expect(element.querySelector('app-chip button')).toBeNull();
    expect(element.querySelector('.summary')?.textContent).toBe('Customer data platform.');
  });

  it('makes a quoted minus a button that asks to reveal its quote', () => {
    const fixture = render({
      title: 'Red band',
      chips: [
        { kind: 'minus', text: 'Consulting', n: 2 },
        { kind: 'minus', text: 'Salary', n: 5 },
      ],
      quoted: new Set([2]),
    });
    const revealed: number[] = [];
    fixture.componentInstance.reveal.subscribe((n) => revealed.push(n));
    const element: HTMLElement = fixture.nativeElement;

    const buttons = element.querySelectorAll('app-chip button');
    expect(buttons).toHaveLength(1);
    (buttons[0] as HTMLButtonElement).click();

    expect(revealed).toEqual([2]);
    expect(element.querySelector('.breakdown')).toBeNull();
    expect(element.querySelector('h4 small')).toBeNull();
  });
});
