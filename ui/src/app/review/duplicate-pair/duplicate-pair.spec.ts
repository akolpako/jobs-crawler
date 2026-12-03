import { located, unrecognised, vacancyPlace } from '../../api/place-testing';
import { TestBed } from '@angular/core/testing';
import { DuplicatePair } from './duplicate-pair';

describe('DuplicatePair', () => {
  it('shows both postings and the similarity, and passes on the call', () => {
    const fixture = TestBed.createComponent(DuplicatePair);
    fixture.componentRef.setInput('postings', [
      {
        from: 'jobs.ch, 11 Nov',
        role: 'Senior Engineer',
        company: 'Brunnmatt',
        location: located('Bern', vacancyPlace('bern', 'Bern', 'Bern')),
        url: 'https://a.example',
      },
      {
        from: 'LinkedIn, 13 Nov',
        role: 'Senior Java Engineer',
        company: 'Brunnmatt',
        location: unrecognised('Bern-Mittelland'),
        url: null,
      },
    ]);
    fixture.componentRef.setInput('similarity', 0.74);
    fixture.componentRef.setInput('threshold', 0.9);
    const calls: string[] = [];
    fixture.componentInstance.merge.subscribe(() => calls.push('merge'));
    fixture.componentInstance.notDuplicate.subscribe(() => calls.push('not'));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect([...element.querySelectorAll('.from')].map((e) => e.textContent)).toEqual([
      'jobs.ch, 11 Nov',
      'LinkedIn, 13 Nov',
    ]);
    expect(element.querySelector('a.role')?.getAttribute('href')).toBe('https://a.example');
    expect(element.querySelector('b.role')?.textContent).toBe('Senior Java Engineer');
    expect([...element.querySelectorAll('.where')].map((e) => e.textContent?.trim())).toEqual([
      'Brunnmatt, Bern',
      'Brunnmatt, Bern-Mittelland',
    ]);
    expect(element.querySelectorAll('.where .unrec')).toHaveLength(1);
    expect(element.querySelector('app-similarity')?.textContent).toContain('74%');

    const buttons = element.querySelectorAll<HTMLButtonElement>('.actions button');
    buttons[0].click();
    buttons[1].click();
    expect(calls).toEqual(['merge', 'not']);
  });

  it('says why with a link to the decisions on the pair, and offers Compare', () => {
    const fixture = TestBed.createComponent(DuplicatePair);
    fixture.componentRef.setInput('postings', [
      { from: 'a', role: 'A', company: 'C', location: unrecognised(null), url: null },
      { from: 'b', role: 'B', company: 'C', location: unrecognised(null), url: null },
    ]);
    fixture.componentRef.setInput('similarity', 0.74);
    fixture.componentRef.setInput('threshold', 0.9);
    fixture.componentRef.setInput('why', 'Text 74% contained, below 90%.');
    fixture.componentRef.setInput('decisionsHref', '/collect/duplicates?pair=v1%3Av2');
    const calls: string[] = [];
    fixture.componentInstance.compare.subscribe(() => calls.push('compare'));
    fixture.componentInstance.decisionsOpened.subscribe(() => calls.push('decisions'));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    const link = element.querySelector<HTMLAnchorElement>('.why-line a')!;

    link.click();
    element.querySelectorAll<HTMLButtonElement>('.actions button')[2].click();

    expect(element.querySelector('.why-line')?.textContent).toContain(
      'Text 74% contained, below 90%.',
    );
    expect(link.getAttribute('href')).toBe('/collect/duplicates?pair=v1%3Av2');
    expect(calls).toEqual(['decisions', 'compare']);
  });
});
