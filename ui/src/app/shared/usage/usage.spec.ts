import { TestBed } from '@angular/core/testing';
import { Usage } from './usage';

describe('Usage', () => {
  function render(used: number, limit: number): HTMLElement {
    const fixture = TestBed.createComponent(Usage);
    fixture.componentRef.setInput('used', used);
    fixture.componentRef.setInput('limit', limit);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('.use');
  }

  it('fills the share of the limit used', () => {
    const use = render(100, 400);

    expect(use.querySelector<HTMLElement>('.fill')?.style.width).toBe('25%');
    expect(use.classList).not.toContain('full');
    expect(use.textContent?.trim()).toBe('100 / 400 requests today');
    expect(use.title).toBe('');
  });

  it('turns amber when the limit is reached', () => {
    const use = render(420, 400);

    expect(use.classList).toContain('full');
    expect(use.querySelector<HTMLElement>('.fill')?.style.width).toBe('100%');
  });
});
