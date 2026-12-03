import { TestBed } from '@angular/core/testing';
import { Steps } from './steps';

function texts(root: HTMLElement, selector: string): string[] {
  return [...root.querySelectorAll(selector)].map(
    (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
  );
}

describe('Steps', () => {
  function states(status: string): (string | undefined)[] {
    const fixture = TestBed.createComponent(Steps);
    fixture.componentRef.setInput('status', status);
    fixture.detectChanges();
    return [...fixture.nativeElement.querySelectorAll('li')].map((li: Element) => li.className);
  }

  it.each([
    ['shortlisted', ['now', 'todo', 'todo', 'todo']],
    ['preparing', ['done', 'now', 'todo', 'todo']],
    ['prepared', ['done', 'done', 'now', 'todo']],
    ['applied', ['done', 'done', 'done', 'done']],
  ])('marks the steps of %s', (status, expected) => {
    expect(states(status)).toEqual(expected);
  });

  it('names the steps and the current one', () => {
    const fixture = TestBed.createComponent(Steps);
    fixture.componentRef.setInput('status', 'prepared');
    fixture.detectChanges();

    expect(texts(fixture.nativeElement, 'li')).toEqual([
      'Shortlisted (done)',
      'In work (done)',
      'Ready',
      'Applied',
    ]);
    expect(fixture.nativeElement.querySelector('[aria-current=step]').textContent.trim()).toBe(
      'Ready',
    );
  });
});
