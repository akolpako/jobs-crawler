import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { StageHint } from './stage-hint';

@Component({
  imports: [StageHint],
  template: `<app-stage-hint title="Schedule" note="on"
    ><p>Every day at 06:00.</p></app-stage-hint
  >`,
})
class Host {}

describe('StageHint', () => {
  it('says who acts at the stage in a card', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('h2')?.textContent).toBe('Schedule');
    expect(element.querySelector('.note')?.textContent).toBe('on');
    expect(element.querySelector('.hint p')?.textContent).toBe('Every day at 06:00.');
  });
});
