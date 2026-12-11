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

  it('shows each item with its status and a link to where it is handled', () => {
    const element = render([
      { status: 'warn', text: 'LinkedIn is blocked.', linkLabel: 'Collect', link: '/collect' },
      {
        status: 'idle',
        text: '9 wait for the agent.',
        linkLabel: 'Evaluate',
        link: '/evaluate',
        queryParams: { view: 'waiting' },
      },
    ]);

    const rows = [...element.querySelectorAll('li')];
    expect(rows[0].textContent).toContain('LinkedIn is blocked.');
    expect(rows[0].querySelector('app-status-icon')).not.toBeNull();
    expect(rows.map((li) => li.querySelector('a')?.getAttribute('href'))).toEqual([
      '/collect',
      '/evaluate?view=waiting',
    ]);
  });

  it('says Waiting on a queue that waits and keeps the word of the other states', () => {
    const element = render([
      { status: 'idle', text: '9 wait for the agent.', linkLabel: 'Evaluate', link: '/evaluate' },
      { status: 'warn', text: 'LinkedIn is blocked.', linkLabel: 'Collect', link: '/collect' },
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
