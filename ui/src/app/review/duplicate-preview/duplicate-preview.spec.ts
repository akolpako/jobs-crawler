import { vacancyPlace } from '../../api/place-testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DuplicateOriginal } from '../../api/review';
import { row } from '../test-data';
import { DuplicatePreview } from './duplicate-preview';

const ORIGINAL: DuplicateOriginal = {
  id: 'v1',
  role: 'Senior Java Engineer – Tax Platform',
  company: 'Brunnmatt Systems',
  city: 'Bern',
  places: [vacancyPlace('bern', 'Bern', 'Bern')],
  remoteSpelling: null,
  noPlaceSpelling: null,
  status: 'new',
  postedAt: '2026-11-11',
  sources: [
    {
      source: 'linkedin',
      externalId: '1234567890',
      url: 'https://www.linkedin.com/jobs/view/1234567890/',
      postedAt: '2026-11-11',
      lastSeenAt: '2026-11-16T06:00:00Z',
    },
  ],
  similarity: 0.74,
};

describe('DuplicatePreview', () => {
  let fixture: ComponentFixture<DuplicatePreview>;
  let element: HTMLElement;

  function render(compact = false): void {
    fixture = TestBed.createComponent(DuplicatePreview);
    fixture.componentRef.setInput(
      'row',
      row({ id: 'v2', role: 'Senior Software Engineer (Java)', duplicate: ORIGINAL }),
    );
    fixture.componentRef.setInput('threshold', 0.9);
    fixture.componentRef.setInput('sourceNames', { jobsch: 'jobs.ch', linkedin: 'LinkedIn' });
    fixture.componentRef.setInput('compact', compact);
    fixture.detectChanges();
    element = fixture.nativeElement as HTMLElement;
  }

  function postings(): string[] {
    return [...element.querySelectorAll('.pair > div')].map((side) =>
      [...side.children].map((part) => part.textContent?.trim()).join(' '),
    );
  }

  it('shows the earlier posting first, then this one, with site and date', () => {
    render();

    expect(postings()).toEqual([
      'LinkedIn, 11 Nov Senior Java Engineer – Tax Platform Brunnmatt Systems, Bern',
      'jobs.ch, 13 Nov Senior Software Engineer (Java) Halden Pay AG, Zurich',
    ]);
  });

  it('links each posting to its site', () => {
    render();

    const links = [...element.querySelectorAll<HTMLAnchorElement>('.pair a')].map((a) => a.href);
    expect(links).toEqual([
      'https://www.linkedin.com/jobs/view/1234567890/',
      'https://jobs.example/1',
    ]);
  });

  it('shows the similarity against the threshold', () => {
    render();

    expect(element.querySelector('[role="meter"]')?.getAttribute('aria-valuenow')).toBe('74');
    expect(element.textContent).toContain('merges from 90%');
  });

  it('emits merge and notDuplicate from its buttons', () => {
    render();
    const merged = vi.fn();
    const kept = vi.fn();
    fixture.componentInstance.merge.subscribe(merged);
    fixture.componentInstance.notDuplicate.subscribe(kept);

    element
      .querySelectorAll<HTMLButtonElement>('.actions button')
      .forEach((button) => button.click());

    expect([merged.mock.calls.length, kept.mock.calls.length]).toEqual([1, 1]);
  });

  it('leaves out the head when compact', () => {
    render(true);

    expect(element.querySelector('h3')).toBeNull();
  });
});
