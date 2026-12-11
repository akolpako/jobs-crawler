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

  it('ends with Close', () => {
    const { element, calls } = render();

    element.querySelector<HTMLButtonElement>('.cmp-head button')!.click();

    expect(calls).toContain('close');
  });
});
