import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AttentionList } from './attention';
import { tipOf } from '../../shared/tip/tip-testing';

describe('AttentionList', () => {
  function render(items: unknown[]): HTMLElement {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(AttentionList);
    fixture.componentRef.setInput('items', items);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('shows each item with its status and a button to where it is fixed', () => {
    const element = render([
      {
        status: 'warn',
        text: 'LinkedIn stopped.',
        fix: 'Source settings',
        link: '/settings/sources',
      },
      {
        status: 'idle',
        text: '9 wait for evaluation.',
        fix: 'Evaluate',
        link: '/evaluate',
        queryParams: { view: 'waiting' },
      },
    ]);

    const rows = [...element.querySelectorAll('li')];
    expect(rows[0].textContent).toContain('LinkedIn stopped.');
    expect(rows[0].querySelector('app-status-icon .st')?.getAttribute('tabindex')).toBe('0');
    expect(
      rows.map((li) => [
        li.querySelector('a.btn')?.getAttribute('href'),
        li.querySelector('a.btn')?.textContent,
      ]),
    ).toEqual([
      ['/settings/sources', 'Source settings'],
      ['/evaluate?view=waiting', 'Evaluate'],
    ]);
  });

  it('has no button for an item with nothing to fix', () => {
    const element = render([
      { status: 'idle', label: 'Did not run', text: 'jobs.ch did not run (ran 12 minutes ago).' },
    ]);

    expect(element.querySelector('li .text')?.textContent).toBe(
      'jobs.ch did not run (ran 12 minutes ago).',
    );
    expect(element.querySelector('.btn')).toBeNull();
  });

  it('starts the run again from a button that has an act', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(AttentionList);
    fixture.componentRef.setInput('items', [
      { status: 'fail', text: 'Evaluation stopped.', fix: 'Try again', act: 'evaluate' },
    ]);
    fixture.detectChanges();
    const acts: string[] = [];
    fixture.componentInstance.acted.subscribe((act) => acts.push(act));

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button.btn')?.click();

    expect(acts).toEqual(['evaluate']);
  });

  it('marks busy only the button of an act being sent', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(AttentionList);
    fixture.componentRef.setInput('items', [
      { status: 'fail', text: 'Evaluation stopped.', fix: 'Try again', act: 'evaluate' },
      { status: 'fail', text: 'jobs.ch failed.', fix: 'Collect again', act: 'collect' },
    ]);
    fixture.componentRef.setInput('busy', ['evaluate', 'stop']);
    fixture.detectChanges();
    const acts: string[] = [];
    fixture.componentInstance.acted.subscribe((act) => acts.push(act));
    const buttons = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')];

    buttons.forEach((button) => button.click());

    expect(acts).toEqual(['collect']);
    expect(
      buttons.map((button) => [
        button.getAttribute('aria-disabled'),
        button.getAttribute('aria-busy'),
        button.disabled,
      ]),
    ).toEqual([
      ['true', 'true', false],
      [null, null, false],
    ]);
  });

  it('says the word it is given on the icon and keeps the word of the other states', () => {
    const element = render([
      { status: 'idle', label: 'Waiting', text: '9 wait.', fix: 'Evaluate', link: '/evaluate' },
      { status: 'warn', text: 'jobs.ch used all.', fix: 'Source settings', link: '/settings' },
    ]);

    expect(
      [...element.querySelectorAll('li .st')].map((icon) => [
        tipOf(icon),
        icon.querySelector('.sr-only')?.textContent,
      ]),
    ).toEqual([
      ['Waiting', 'Waiting'],
      ['Finished with a problem', 'Finished with a problem'],
    ]);
  });

  it('says when nothing needs attention', () => {
    expect(render([]).querySelector('.none')?.textContent).toBe('Nothing needs you now.');
  });
});
