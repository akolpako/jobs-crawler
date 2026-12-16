import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { RunDay, RunList } from './run-list';
import { tipOf } from '../tip/tip-testing';

const DAYS: RunDay[] = [
  {
    day: 'Today',
    rows: [
      {
        id: 'a',
        status: 'warn',
        statusText: 'Finished with a problem',
        title: '06:00, schedule',
        summary: '11 new, LinkedIn blocked',
        took: '4 min',
      },
    ],
  },
  {
    day: 'Yesterday',
    rows: [
      {
        id: 'b',
        status: 'idle',
        statusText: 'Skipped',
        title: '18:42, Collect now',
        summary: 'skipped',
        took: '0 s',
      },
      {
        id: 'c',
        status: 'ok',
        statusText: 'Succeeded',
        title: '06:00, schedule',
        summary: '23 new',
        took: '6 min',
      },
    ],
  },
];

describe('RunList', () => {
  it('wraps only a summary that asks for it', () => {
    const [day] = DAYS;
    const rows = [day.rows[0], { ...day.rows[0], id: 'w', wraps: true }];
    const fixture = TestBed.createComponent(RunList);
    fixture.componentRef.setInput('days', [{ ...day, rows }]);
    fixture.detectChanges();
    const summaries: HTMLElement[] = [...fixture.nativeElement.querySelectorAll('.sub')];

    expect(summaries.map((each) => each.classList.contains('wraps'))).toEqual([false, true]);
  });

  it('groups the starts by day and marks the current one', () => {
    const fixture = TestBed.createComponent(RunList);
    fixture.componentRef.setInput('days', DAYS);
    fixture.componentRef.setInput('current', 'c');
    const selected: string[] = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect([...element.querySelectorAll('h3')].map((h) => h.textContent)).toEqual([
      'Today',
      'Yesterday',
    ]);
    const rows = [...element.querySelectorAll('li')];
    expect(rows.map((row) => row.querySelector('b')?.textContent)).toEqual([
      '06:00, schedule',
      '18:42, Collect now',
      '06:00, schedule',
    ]);
    expect(tipOf(rows[0].querySelector('.st')!)).toBe('Finished with a problem');
    expect(rows[0].querySelector('.sub')?.textContent).toBe('11 new, LinkedIn blocked');
    expect(rows[2].classList).toContain('is-current');

    rows[1].querySelector('button')?.click();
    expect(selected).toEqual(['b']);
  });

  it('as one Tab stop moves the current run with the arrows across days', () => {
    const fixture = TestBed.createComponent(RunList);
    fixture.componentRef.setInput('days', DAYS);
    fixture.componentRef.setInput('current', 'a');
    fixture.componentRef.setInput('oneStop', true);
    const selected: string[] = [];
    fixture.componentInstance.picked.subscribe((id) => selected.push(id));
    fixture.detectChanges();
    const rows = [...(fixture.nativeElement as HTMLElement).querySelectorAll('li')];

    expect(rows.map((row) => row.getAttribute('tabindex'))).toEqual(['0', '-1', '-1']);
    expect(rows[0].getAttribute('aria-current')).toBe('true');
    rows[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));
    rows[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true }));
    expect(selected).toEqual(['b', 'c']);
  });

  it('as one Tab stop shows the expansion under the current row only', () => {
    const fixture = TestBed.createComponent(Expanding);
    fixture.detectChanges();
    const rows = [...(fixture.nativeElement as HTMLElement).querySelectorAll('li')];

    expect(rows.map((row) => row.querySelector('.details')?.textContent?.trim() ?? null)).toEqual([
      null,
      'The pane of the run',
      null,
    ]);
  });
});

@Component({
  imports: [RunList],
  template: `
    <app-run-list oneStop [days]="days" current="b" [expansion]="pane" />
    <ng-template #pane>The pane of the run</ng-template>
  `,
})
class Expanding {
  readonly days = DAYS;
}
