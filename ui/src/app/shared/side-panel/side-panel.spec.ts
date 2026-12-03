import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SidePanel } from './side-panel';

@Component({
  imports: [SidePanel],
  template: `
    <app-side-panel title="Collect">
      <nav>lists</nav>
      <section cards>schedule</section>
    </app-side-panel>
  `,
})
class Host {}

describe('SidePanel', () => {
  it('shows the title, the navigation and the cards at the bottom', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const panel: HTMLElement = fixture.nativeElement.querySelector('app-side-panel');

    expect(panel.getAttribute('aria-label')).toBe('Collect');
    expect(panel.querySelector('h1')?.textContent).toBe('Collect');
    expect(panel.querySelector('nav')?.textContent).toBe('lists');
    expect(panel.querySelector('.cards section')?.textContent).toBe('schedule');
  });
});
