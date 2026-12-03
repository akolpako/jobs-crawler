import { TestBed } from '@angular/core/testing';
import { Metrics } from './metrics';

describe('Metrics', () => {
  it('shows each number with its label and context', () => {
    const fixture = TestBed.createComponent(Metrics);
    fixture.componentRef.setInput('metrics', [
      { label: 'Found', value: 86, context: '251 open in total' },
      { label: 'Applied', value: 1 },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect([...element.querySelectorAll('dt')].map((dt) => dt.textContent)).toEqual([
      'Found',
      'Applied',
    ]);
    expect(element.querySelector('dd')?.firstChild?.textContent?.trim()).toBe('86');
    expect(element.querySelectorAll('small')).toHaveLength(1);
    expect(element.querySelector('small')?.textContent).toBe('251 open in total');
  });
});
