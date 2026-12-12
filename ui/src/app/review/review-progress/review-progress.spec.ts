import { TestBed } from '@angular/core/testing';
import { ReviewProgress } from './review-progress';

describe('ReviewProgress', () => {
  function render(left: number, total: number): HTMLElement {
    const fixture = TestBed.createComponent(ReviewProgress);
    fixture.componentRef.setInput('left', left);
    fixture.componentRef.setInput('total', total);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('says how many are left, and in its bubble how many are decided of how many', () => {
    const element = render(3, 8);

    expect(element.textContent?.replace(/\s+/g, ' ').trim()).toBe('3 left');
    expect(element.querySelector('[aria-description]')?.getAttribute('aria-description')).toBe(
      'Vacancies of the groups decided in this visit: 5 of 8.',
    );
  });

  it('prints no zero once everything is decided, the ring full', () => {
    const element = render(0, 8);

    expect(element.textContent?.trim()).toBe('');
    expect(element.querySelector('[aria-description]')?.getAttribute('aria-description')).toBe(
      'Vacancies of the groups decided in this visit: 8 of 8.',
    );
  });

  it('fills the ring as vacancies are decided', () => {
    const offset = (element: HTMLElement) =>
      Number(element.querySelector('.bar')?.getAttribute('stroke-dashoffset'));

    expect(offset(render(8, 8))).toBeCloseTo(2 * Math.PI * 9);
    expect(offset(render(4, 8))).toBeCloseTo(Math.PI * 9);
    expect(offset(render(0, 8))).toBe(0);
    expect(offset(render(0, 0))).toBe(0);
  });
});
