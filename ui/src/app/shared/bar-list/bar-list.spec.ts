import { TestBed } from '@angular/core/testing';
import { BarList } from './bar-list';

describe('BarList', () => {
  function render(bars: unknown): HTMLElement {
    const fixture = TestBed.createComponent(BarList);
    fixture.componentRef.setInput('bars', bars);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('draws the bars on one scale from zero', () => {
    const element = render([
      { label: 'Found', value: 80 },
      { label: 'Passed', value: 20, quiet: true },
    ]);

    const fills = [...element.querySelectorAll<HTMLElement>('.fill')];
    expect(fills.map((fill) => fill.style.width)).toEqual(['100%', '25%']);
    expect(fills[1].classList).toContain('quiet');
    expect([...element.querySelectorAll('.val')].map((val) => val.textContent)).toEqual([
      '80',
      '20',
    ]);
  });

  it('draws empty bars when every value is zero', () => {
    const element = render([{ label: 'Applied', value: 0 }]);

    expect(element.querySelector<HTMLElement>('.fill')?.style.width).toBe('0%');
  });
});
