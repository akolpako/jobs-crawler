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

  it('keeps quiet on one page when asked to, and still says the count', () => {
    const fixture = TestBed.createComponent(Pager);
    fixture.componentRef.setInput('size', 50);
    fixture.componentRef.setInput('total', 12);
    fixture.componentRef.setInput('onePageQuiet', true);
    fixture.componentRef.setInput('page', 0);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('nav span')?.textContent).toContain('1–12 of 12');
    expect(buttons(element)).toEqual([]);
  });
});
