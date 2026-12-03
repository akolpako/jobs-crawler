import { TestBed } from '@angular/core/testing';
import { Timeline } from './timeline';

describe('Timeline', () => {
  it('lists events newest first', () => {
    const fixture = TestBed.createComponent(Timeline);
    fixture.componentRef.setInput('events', [
      { date: '2026-11-02', text: 'Sent.' },
      { date: '2026-11-10', status: 'Interview', text: 'First call.' },
    ]);
    fixture.detectChanges();

    const items = [...fixture.nativeElement.querySelectorAll('li')].map((li: Element) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(items).toEqual(['10 Nov 2026Interview. First call.', '2 Nov 2026 Sent.']);
  });
});

describe('Timeline in lines', () => {
  it('gives each event one line with its time after the status', () => {
    const fixture = TestBed.createComponent(Timeline);
    fixture.componentRef.setInput('layout', 'line');
    fixture.componentRef.setInput('events', [
      {
        date: new Date(2026, 10, 20, 13, 24).toISOString(),
        status: 'Passed the filter',
        text: 'agent',
      },
      { date: new Date(2026, 10, 20, 9, 5).toISOString(), status: 'Found', text: 'system' },
    ]);
    fixture.detectChanges();

    const items = [...fixture.nativeElement.querySelectorAll('li')].map((li: Element) =>
      li.textContent?.replace(/\s+/g, ' ').trim(),
    );
    expect(items).toEqual([
      'Passed the filter, 20 Nov 13:24, agent',
      'Found, 20 Nov 09:05, system',
    ]);
  });
});

describe('Timeline of events', () => {
  it('tags a status change, names a note and closes with the day it began', () => {
    const fixture = TestBed.createComponent(Timeline);
    fixture.componentRef.setInput('layout', 'events');
    fixture.componentRef.setInput('events', [
      { date: '2026-11-19', when: '19 Nov', kind: 'note', text: 'Technical interview.' },
      { date: '2026-11-09', when: '9 Nov', kind: 'status', status: 'Interview', text: 'Call.' },
      { date: '2026-11-06', when: '6 Nov', kind: 'sent', text: 'Sent through jobs.ch.' },
    ]);
    fixture.detectChanges();

    const items = [...fixture.nativeElement.querySelectorAll('li')].map((li: Element) => [
      li.className,
      li.textContent?.replace(/\s+/g, ' ').trim(),
    ]);
    expect(items).toEqual([
      ['note', '19 Nov note Technical interview.'],
      ['status', '9 Nov Interview Call.'],
      ['sent', '6 Nov sent Sent through jobs.ch.'],
    ]);
    expect(fixture.nativeElement.querySelector('li.status app-pill')).not.toBeNull();
  });
});
