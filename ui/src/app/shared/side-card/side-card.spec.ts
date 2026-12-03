import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SideCard } from './side-card';

@Component({
  imports: [SideCard],
  template: `<app-side-card title="Requests today" note="resets at 00:00"
    ><p>jobs.ch</p></app-side-card
  >`,
})
class Host {}

describe('SideCard', () => {
  it('shows the title, the note and the content', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const card: HTMLElement = fixture.nativeElement.querySelector('section');

    expect(card.getAttribute('aria-label')).toBe('Requests today');
    expect(card.querySelector('.note')?.textContent).toBe('resets at 00:00');
    expect(card.querySelector('.body p')?.textContent).toBe('jobs.ch');
  });
});
