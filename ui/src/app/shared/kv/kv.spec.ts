import { TestBed } from '@angular/core/testing';
import { Kv } from './kv';

describe('Kv', () => {
  it('shows pairs, a label with its bubble where given', () => {
    const fixture = TestBed.createComponent(Kv);
    fixture.componentRef.setInput('pairs', [
      { label: 'Duration', value: '4 min' },
      { label: 'Text budget ran out', value: 'More texts wait', hint: 'limit' },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect([...element.querySelectorAll('dt')].map((dt) => dt.textContent?.trim())).toEqual([
      'Duration',
      'Text budget ran out',
    ]);
    expect([...element.querySelectorAll('dd')].map((dd) => dd.textContent)).toEqual([
      '4 min',
      'More texts wait',
    ]);
    expect(
      [...element.querySelectorAll('dt [aria-description]')].map((it) =>
        it.getAttribute('aria-description'),
      ),
    ).toEqual(['limit']);
  });

  it('shows badges instead of the value where given', () => {
    const fixture = TestBed.createComponent(Kv);
    fixture.componentRef.setInput('pairs', [
      {
        label: 'Marks',
        value: 'Office',
        chips: [{ kind: 'mark', text: 'Office', hint: 'The office mode is not stated' }],
      },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('dd app-chip .mark')?.getAttribute('aria-description')).toBe(
      'The office mode is not stated',
    );
  });

  it('shows a status tag with grey words after it, a link and a missing value in grey', () => {
    const fixture = TestBed.createComponent(Kv);
    fixture.componentRef.setInput('pairs', [
      { label: 'Status', value: 'since 9 Nov', pill: { text: 'Interview', tone: 'neutral' } },
      { label: 'Posting', value: 'jobs.ch', href: 'https://www.jobs.ch/en/vacancies/detail/1/' },
      { label: 'Salary', value: 'not recorded', faint: true },
    ]);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(
      [...element.querySelectorAll('dd')].map((dd) => dd.textContent?.replace(/\s+/g, ' ').trim()),
    ).toEqual(['Interview since 9 Nov', 'jobs.ch ↗', 'not recorded']);
    const link = element.querySelector('dd a') as HTMLAnchorElement;
    expect([link.href, link.target]).toEqual([
      'https://www.jobs.ch/en/vacancies/detail/1/',
      '_blank',
    ]);
    expect([...element.querySelectorAll('.faint')].map((it) => it.textContent?.trim())).toEqual([
      'since 9 Nov',
      'not recorded',
    ]);
  });
});
