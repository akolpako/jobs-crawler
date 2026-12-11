import { located, unrecognised, vacancyPlace } from '../../api/place-testing';
import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { PickItem, PickList } from './pick-list';

@Component({
  imports: [PickList],
  template: `<app-pick-list
    label="Filtered out"
    [items]="items"
    [current]="current()"
    (picked)="current.set($event)"
  />`,
})
class Host {
  readonly items: PickItem[] = [
    {
      key: 'v1',
      role: 'Senior Java Engineer',
      company: 'Acme AG',
      location: located('3011 Bern', vacancyPlace('bern', 'Bern', 'Bern')),
      pill: 'Language',
      tone: 'warn',
      date: '14 Nov',
    },
    {
      key: 'v2',
      role: 'Java Developer',
      company: null,
      location: unrecognised(null),
      pill: 'Level',
      tone: 'warn',
      date: '',
      score: { value: 66, band: 'yellow' },
    },
    {
      key: 'v3',
      role: 'Tech Lead Payments',
      company: 'Halden Pay AG',
      location: unrecognised(null),
      date: 'closed 14 Nov',
      dateHint: 'Posted 12 Nov',
      score: { value: 88, band: 'green', breakdown: '+4 Lead scope, +3 Java = 7, 88/100' },
      outcome: { text: 'Applied today.', tone: 'ok' },
    },
  ];
  readonly current = signal<string | null>('v1');
}

describe('PickList', () => {
  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the role, where, the pill and the date of every row', async () => {
    const element = await render();

    const rows = [...element.querySelectorAll('li')].map((li) => [
      li.querySelector('.role')?.textContent,
      li.querySelector('.where')?.textContent,
      li.querySelector('app-pill')?.textContent?.trim(),
      li.querySelector('.date')?.textContent ?? null,
    ]);
    expect(rows).toEqual([
      ['Senior Java Engineer', 'Acme AG, Bern', 'Language', '14 Nov'],
      ['Java Developer', 'Hidden employer', 'Level', null],
      ['Tech Lead Payments', 'Halden Pay AG', undefined, 'closed 14 Nov'],
    ]);
    expect(element.querySelector('ol')?.getAttribute('aria-label')).toBe('Filtered out');
    const scores = [...element.querySelectorAll('li')].map(
      (li) => li.querySelector('app-score')?.textContent?.trim() ?? null,
    );
    expect(scores).toEqual([null, '66', '88']);
    expect(element.querySelectorAll('li')[1].querySelector('.score')?.classList).toContain(
      'yellow',
    );
  });

  it('shows the score and the date without a pill in a list of one status', async () => {
    const fixture = TestBed.createComponent(PickList);
    fixture.componentRef.setInput('label', 'Not started');
    fixture.componentRef.setInput('items', [
      {
        key: 'v3',
        role: 'Tech Lead Payments',
        company: 'Halden Pay AG',
        location: unrecognised('Zürich'),
        date: '13 Nov',
        score: { value: 88, band: 'green' },
      },
    ] satisfies PickItem[]);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('app-pill')).toBeNull();
    expect(element.querySelector('app-score')?.textContent?.trim()).toBe('88');
    expect(element.querySelector('.date')?.textContent).toBe('13 Nov');
  });

  it('cuts a long role after two lines and keeps all of it for the bubble, company and city in one line', async () => {
    const element = await render();
    const role = element.querySelector('.role') as HTMLElement;

    expect(role.hasAttribute('title')).toBe(false);
    expect(getComputedStyle(role).maxHeight).toBe('40px');
    expect(getComputedStyle(role).lineHeight).toBe('20px');
    expect(getComputedStyle(element.querySelector('.where') as HTMLElement).whiteSpace).toBe(
      'nowrap',
    );
  });

  it('marks the current row and selects another by a click', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const buttons = element.querySelectorAll('button');

    expect(buttons[0].getAttribute('aria-pressed')).toBe('true');
    buttons[1].click();
    await fixture.whenStable();

    expect(fixture.componentInstance.current()).toBe('v2');
    expect(buttons[1].getAttribute('aria-pressed')).toBe('true');
    expect(element.querySelectorAll('li')[1].classList).toContain('is-current');
  });

  it('shows the logo of a company that has one and the initials of the others', async () => {
    const fixture = TestBed.createComponent(PickList);
    fixture.componentRef.setInput('label', 'Waiting');
    fixture.componentRef.setInput('items', [
      {
        key: 'v1',
        role: 'Tech Lead Payments',
        company: 'Halden Pay AG',
        logo: '/api/companies/c1/logo',
        location: unrecognised('Zürich'),
        date: '13 Nov',
      },
      {
        key: 'v2',
        role: 'Java Engineer',
        company: 'Aare Data AG',
        location: unrecognised('Bern'),
        date: '12 Nov',
      },
    ] satisfies PickItem[]);
    await fixture.whenStable();
    const avatars = [...(fixture.nativeElement as HTMLElement).querySelectorAll('.avatar')];

    expect(
      avatars.map(
        (avatar) => avatar.querySelector('img')?.getAttribute('src') ?? avatar.textContent,
      ),
    ).toEqual(['/api/companies/c1/logo', 'AD']);
  });

  it('spells out the breakdown of a score in its bubble, none without one', async () => {
    const element = await render();

    expect(
      [...element.querySelectorAll('app-score .score')].map((score) =>
        score.getAttribute('aria-description'),
      ),
    ).toEqual([null, '+4 Lead scope, +3 Java = 7, 88/100']);
  });

  it('gives the date its hint and dims a decided row with what was done', async () => {
    const element = await render();
    const decided = element.querySelectorAll('li')[2];

    expect(decided.querySelector('.date')?.getAttribute('aria-description')).toBe('Posted 12 Nov');
    expect(decided.classList).toContain('is-decided');
    expect(decided.querySelector('.outcome')?.textContent).toBe('Applied today.');
    expect(element.querySelectorAll('li.is-decided')).toHaveLength(1);
  });
});
