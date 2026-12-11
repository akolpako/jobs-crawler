import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { More } from './more';

@Component({
  imports: [More],
  template: `<app-more label="More on the company"><p>A second office opened.</p></app-more>`,
})
class Host {}

describe('More', () => {
  it('keeps the rest closed behind its line until the user opens it', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const details: HTMLDetailsElement = fixture.nativeElement.querySelector('details');

    expect(details.open).toBe(false);
    expect(details.querySelector('summary')?.textContent?.trim()).toBe('More on the company');

    details.querySelector('summary')?.click();

    expect(details.open).toBe(true);
    expect(details.querySelector('.rest p')?.textContent).toBe('A second office opened.');
  });
});
