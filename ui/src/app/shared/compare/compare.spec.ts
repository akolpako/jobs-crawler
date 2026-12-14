import { TestBed } from '@angular/core/testing';
import { comparison } from '../../duplicates/test-data';
import { Compare, CompareActions, textParts } from './compare';

describe('textParts', () => {
  it('cuts a text into its chunks with what lies between them plain', () => {
    expect(textParts(comparison().other)).toEqual([
      { text: 'Lead the team.', kind: 'common' },
      { text: '\n', kind: 'plain' },
      { text: 'Seniority level: Senior', kind: 'skipped' },
    ]);
  });

  it('has no parts without a text', () => {
    expect(textParts({ ...comparison().vacancy, text: null, chunks: [] })).toEqual([]);
  });
});

describe('Compare', () => {
  function render(actions: CompareActions = 'merge-or-keep', done: string | null = null) {
    const fixture = TestBed.createComponent(Compare);
    fixture.componentRef.setInput('comparison', comparison());
    fixture.componentRef.setInput('sites', {
      jobsch: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
    });
    fixture.componentRef.setInput('line', 'Merged by the system, 13 Nov · 95% contained');
    fixture.componentRef.setInput('actions', actions);
    fixture.componentRef.setInput('done', done);
    fixture.detectChanges();
    const calls: string[] = [];
    const instance = fixture.componentInstance;
    instance.merged.subscribe(() => calls.push('merge'));
    instance.kept.subscribe(() => calls.push('keep'));
    instance.splitted.subscribe(() => calls.push('split'));
    instance.closed.subscribe(() => calls.push('close'));
    return { element: fixture.nativeElement as HTMLElement, calls, fixture };
  }

  it('shows both postings with their texts marked: in both, own, not compared', () => {
    const { element } = render();

    expect(element.querySelector('.cmp-sig')?.textContent).toBe(
      'Merged by the system, 13 Nov · 95% contained',
    );
    expect([...element.querySelectorAll('.cmp-role')].map((b) => b.textContent)).toEqual([
      'Tech Lead Payments',
      'Tech Lead Payments',
    ]);
    expect(element.querySelector('[data-col=a] .own')?.textContent).toBe('Kafka too.');
    expect(element.querySelector('[data-col=b] .skipped')?.getAttribute('aria-description')).toBe(
      'Added by our adapter; not compared',
    );
    expect(element.querySelectorAll('.cmp-text .common')).toHaveLength(2);
  });

  it.each<[CompareActions, string[], string[]]>([
    ['split', ['Split'], ['split']],
    ['merge-or-keep', ['Merge', 'Not a duplicate'], ['merge', 'keep']],
    ['merge', ['Merge'], ['merge']],
  ])('offers what %s allows', (actions, labels, emitted) => {
    const { element, calls } = render(actions);
    const buttons = [...element.querySelectorAll<HTMLButtonElement>('.cmp-actions button')];

    buttons.forEach((button) => button.click());

    expect(buttons.map((button) => button.textContent?.trim())).toEqual(labels);
    expect(calls).toEqual(emitted);
  });

  it('says what the last action did instead of the actions', () => {
    const { element } = render('merge', 'Merged. Split undoes it.');

    expect(element.querySelector('.cmp-done')?.textContent).toBe('Merged. Split undoes it.');
    expect(element.querySelector('.cmp-actions button')).toBeNull();
  });

  it('shows one text at a time by its tab', () => {
    const { element, fixture } = render();

    element.querySelectorAll<HTMLButtonElement>('[role=tab]')[1].click();
    fixture.detectChanges();

    expect(element.querySelector('.cmp-body')?.getAttribute('data-show')).toBe('b');
    expect(element.querySelectorAll('[role=tab]')[1].getAttribute('aria-selected')).toBe('true');
  });

  it('says a failed read alone while there are no texts, and asks to read again', () => {
    const fixture = TestBed.createComponent(Compare);
    fixture.componentRef.setInput('comparison', null);
    fixture.componentRef.setInput('problem', 'The server failed; its log says why.');
    let retries = 0;
    fixture.componentInstance.retried.subscribe(() => retries++);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();

    expect(element.querySelector('app-load-problem .text')?.textContent).toBe(
      'The server failed; its log says why.',
    );
    expect(element.querySelector('.cmp-body')).toBeNull();
    expect(element.querySelector('.cmp-actions')).toBeNull();
    expect(element.textContent).not.toContain('Loading');
    expect(retries).toBe(1);
  });

  it('says it is loading while there are no texts and no problem', () => {
    const fixture = TestBed.createComponent(Compare);
    fixture.componentRef.setInput('comparison', null);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role=status]')?.textContent).toContain('Loading');
  });

  it('offers nothing when what may be done is not known', () => {
    const { element, fixture } = render();

    fixture.componentRef.setInput('actions', null);
    fixture.detectChanges();

    expect(element.querySelector('.cmp-actions button')).toBeNull();
    expect(element.querySelector('.cmp-body')).not.toBeNull();
  });

  it('ends with Close', () => {
    const { element, calls } = render();

    element.querySelector<HTMLButtonElement>('.cmp-head button')!.click();

    expect(calls).toContain('close');
  });
});
