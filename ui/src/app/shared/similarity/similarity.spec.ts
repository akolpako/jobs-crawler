import { TestBed } from '@angular/core/testing';
import { Similarity } from './similarity';

describe('Similarity', () => {
  it('fills the similarity and marks the threshold', () => {
    const fixture = TestBed.createComponent(Similarity);
    fixture.componentRef.setInput('similarity', 0.87);
    fixture.componentRef.setInput('threshold', 0.8);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('[role=meter]')?.getAttribute('aria-valuenow')).toBe('87');
    expect(element.querySelector<HTMLElement>('.fill')?.style.width).toBe('87%');
    expect(element.querySelector<HTMLElement>('.need')?.style.left).toBe('80%');
    expect(element.querySelector('.legend')?.textContent).toContain('Text 87% contained');
    expect(element.querySelector('.legend')?.textContent).toContain('merges from 80%');
  });
});
