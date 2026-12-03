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

  it('says how many are left of how many', () => {
    expect(render(3, 8).textContent?.replace(/\s+/g, ' ').trim()).toBe('3 of 8 left');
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
