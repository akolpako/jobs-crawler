import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Pager } from './pager';

@Component({
  imports: [Pager],
  template: `<app-pager [(page)]="page" [size]="50" [total]="total()" order="newest first" />`,
})
class Host {
  readonly page = signal(0);
  readonly total = signal(120);
}

describe('Pager', () => {
  function render() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  function buttons(element: HTMLElement): HTMLButtonElement[] {
    return [...element.querySelectorAll('button')];
  }

  it('says which rows show and turns pages', () => {
    const { fixture, element } = render();

    expect(element.querySelector('nav span')?.textContent).toBe('1–50 of 120, newest first');
    expect(buttons(element)[0].disabled).toBe(true);

    buttons(element)[1].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.page()).toBe(1);
    expect(element.querySelector('nav span')?.textContent).toContain('51–100 of 120');
  });

  it('stops at the last page', () => {
    const { fixture, element } = render();
    fixture.componentInstance.page.set(2);
    fixture.detectChanges();

    expect(element.querySelector('nav span')?.textContent).toContain('101–120 of 120');
    expect(buttons(element)[1].disabled).toBe(true);
  });

  it('hides itself without rows', () => {
    const { fixture, element } = render();
    fixture.componentInstance.total.set(0);
    fixture.detectChanges();

    expect(element.querySelector('nav')).toBeNull();
  });
});
