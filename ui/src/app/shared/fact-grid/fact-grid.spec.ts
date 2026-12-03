import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FactGrid } from './fact-grid';

describe('FactGrid', () => {
  it('shows each fact as label and value, a link where given', () => {
    const fixture = TestBed.createComponent(FactGrid);
    fixture.componentRef.setInput('facts', [
      { label: 'Salary', value: '120–140k' },
      { label: 'Posting', value: 'jobs.ch', href: 'https://www.jobs.ch/1' },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect([...element.querySelectorAll('dt')].map((dt) => dt.textContent)).toEqual([
      'Salary',
      'Posting',
    ]);
    expect(element.querySelectorAll('dd')[0].textContent?.trim()).toBe('120–140k');
    expect(element.querySelector('dd a')?.getAttribute('href')).toBe('https://www.jobs.ch/1');
  });
});

@Component({
  imports: [FactGrid],
  template: `<ng-template #drawn><b class="drawn">Cham</b></ng-template>
    <app-fact-grid [facts]="[{ label: 'Location', value: 'Cham', template: drawn }]" />`,
})
class WithTemplate {}

describe('FactGrid with a drawn value', () => {
  it('draws the template in place of the value', async () => {
    const fixture = TestBed.createComponent(WithTemplate);
    await fixture.whenStable();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('dd .drawn')?.textContent).toBe('Cham');
  });
});
