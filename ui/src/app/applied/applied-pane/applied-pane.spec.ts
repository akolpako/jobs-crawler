import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { Application } from '../../api/application';
import { application } from '../test-data';
import { AppliedPane } from './applied-pane';
import { EventForm } from './event-form';

const DIR = '/Users/me/Documents/applications/BRISAGO';
const TODAY = '2026-12-01';

const INTERVIEWED = application({
  status: 'interview',
  salary: 'CHF 150k asked',
  events: [
    { at: '2026-11-09', status: 'interview', note: 'Recruiter call.' },
    { at: '2026-11-19', status: null, note: 'Technical interview.' },
  ],
  notePath: `${DIR}/BRISAGO.md`,
  files: [
    { kind: 'cv', path: `${DIR}/CV_Andrea_Muster.pdf` },
    { kind: 'letter', path: `${DIR}/Letter.pdf` },
  ],
  quietDays: 12,
});

describe('AppliedPane', () => {
  let fixture: ComponentFixture<AppliedPane>;
  let opened: number;
  let changed: number;

  function render(shown: Application): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    fixture = TestBed.createComponent(AppliedPane);
    fixture.componentRef.setInput('application', shown);
    fixture.componentRef.setInput('today', TODAY);
    opened = 0;
    fixture.componentInstance.open.subscribe(() => opened++);
    changed = 0;
    fixture.componentInstance.changed.subscribe(() => changed++);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function click(element: HTMLElement, selector: string): void {
    (element.querySelector(selector) as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  function form(): EventForm | null {
    const found = fixture.debugElement.query(By.directive(EventForm));
    return found ? (found.componentInstance as EventForm) : null;
  }

  function texts(element: HTMLElement, selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  it('shows the head with the company linked to Companies', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'h3')).toEqual(['Senior Software Engineer']);
    expect(element.querySelector('.pane-head a')?.getAttribute('href')).toBe('/companies?id=c1');
  });

  it('names a company not in Companies without a link', () => {
    const element = render(application({ companyId: null }));

    expect(element.querySelector('.pane-head a')).toBeNull();
    expect(texts(element, '.pane-head p')).toEqual(['BRISAGO AG']);
  });

  it('shows the facts recorded, the status when it is not Applied', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'app-fact-grid dt')).toEqual([
      'Status',
      'Applied',
      'Channel',
      'Salary',
      'Posting',
    ]);
    expect(texts(element, 'app-fact-grid dd')).toEqual([
      'Interview',
      '6 Nov',
      'jobs.ch',
      'CHF 150k asked',
      'jobs.ch ↗',
    ]);
  });

  it('leaves out what is not recorded and Applied, the default status', () => {
    const element = render(
      application({ vacancyId: null, link: null, channel: null, companyId: null }),
    );

    expect(texts(element, 'app-fact-grid dt')).toEqual(['Applied']);
    expect(texts(element, '.actions button')).toEqual(['Add event', 'Edit details']);
  });

  it('leaves the status to the row above the pane opened under it', () => {
    const element = render(INTERVIEWED);

    fixture.componentRef.setInput('inline', true);
    fixture.detectChanges();

    expect(texts(element, 'app-fact-grid dt')[0]).toBe('Applied');
    expect(element.querySelector('.pane-head')?.classList).toContain('sr-only');
  });

  it('lists the events newest first, without the day applied', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'h4')).toEqual(['Events', 'Files']);
    expect(texts(element, 'app-timeline li')).toEqual([
      '19 Nov note Technical interview.',
      '9 Nov Interview Recruiter call.',
    ]);
  });

  it('names the note first, then the files, with the whole path in the bubble', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'app-files .kind')).toEqual(['Note', 'CV', 'Letter']);
    expect(texts(element, 'app-files .path')).toEqual([
      'BRISAGO.md',
      'CV_Andrea_Muster.pdf',
      'Letter.pdf',
    ]);
    expect(element.querySelector('app-files .path')?.getAttribute('aria-description')).toBe(
      `Click to copy: ${DIR}/BRISAGO.md`,
    );
  });

  it('leaves out events and files when there are none', () => {
    const element = render(application());

    expect(texts(element, 'h4')).toEqual([]);
  });

  it.each([
    ['follow_up' as const, 'Quiet for 25 days.', 'Note a follow-up'],
    ['no_answer' as const, 'No answer 25 days after the follow-up.', 'Mark no answer'],
  ])('says what waits by the reminder %s, with its button', (reminder, said, button) => {
    const element = render(application({ reminder }));

    expect(texts(element, '.reminder .text')).toEqual([said]);
    expect(texts(element, '.reminder button')).toEqual([button]);
  });

  it.each([
    ['follow_up' as const, { note: 'Follow-up sent ' }],
    [
      'no_answer' as const,
      { status: 'no_response', note: 'No answer 25 days after the follow-up' },
    ],
  ])('opens the event form with the note of the reminder %s', (reminder, preset) => {
    const element = render(application({ reminder }));

    click(element, '.reminder button');

    expect(form()?.preset()).toEqual(preset);
    expect(element.querySelector('.actions')).toBeNull();
    expect(element.querySelector('.reminder')).toBeNull();
  });

  it('says in the bubble of Add note that a final status takes notes only', () => {
    const element = render(
      application({
        status: 'rejected',
        events: [{ at: '2026-11-20', status: 'rejected', note: null }],
        nextStatuses: [],
        quietDays: null,
      }),
    );

    expect(texts(element, '.actions button')).toEqual([
      'Add note',
      'Edit details',
      'Open vacancy o',
    ]);
    expect(element.querySelector('.actions button')?.getAttribute('aria-description')).toBe(
      'Rejected is final: only notes can be added.',
    );
  });

  it('asks to open the vacancy', () => {
    const element = render(application());

    click(element, '.actions button:last-child');

    expect(opened).toBe(1);
  });

  it('puts the form of a new event in place of the actions and closes it on Cancel', () => {
    const element = render(application());

    click(element, '.actions button');
    expect(form()?.preset()).toEqual({});
    expect(element.querySelector('.actions')).toBeNull();

    form()?.cancelled.emit();
    fixture.detectChanges();

    expect(form()).toBeNull();
    expect(texts(element, '.actions button')[0]).toBe('Add event');
  });

  it('edits the details in place of the information', () => {
    const element = render(application());

    click(element, '.actions button:nth-child(2)');

    expect(element.querySelector('app-details-form')).not.toBeNull();
    expect(element.querySelector('app-fact-grid')).toBeNull();
    expect(element.querySelector('.actions')).toBeNull();
  });

  it('says what was stored and asks the page to read it again', () => {
    const element = render(application());
    click(element, '.actions button');

    form()?.added.emit('Added: Interview, 1 Dec.');
    fixture.detectChanges();

    expect(texts(element, '.done')).toEqual(['Added: Interview, 1 Dec.']);
    expect(element.querySelector('.actions')).not.toBeNull();
    expect(changed).toBe(1);
  });

  it('keeps the form open when a refusal asks the page to read it again', () => {
    const element = render(application());
    click(element, '.actions button');

    form()?.stale.emit();
    fixture.detectChanges();

    expect(form()).not.toBeNull();
    expect(changed).toBe(1);
  });

  it('keeps the form and the message when the application is read again', () => {
    const element = render(application());
    click(element, '.actions button');
    form()?.stale.emit();

    fixture.componentRef.setInput('application', application({ version: 2 }));
    fixture.detectChanges();

    expect(form()).not.toBeNull();
  });

  it('keeps what was stored when the application is read again', () => {
    const element = render(application());
    click(element, '.actions button');
    form()?.added.emit('Note added, 1 Dec.');

    fixture.componentRef.setInput('application', application({ version: 2 }));
    fixture.detectChanges();

    expect(texts(element, '.done')).toEqual(['Note added, 1 Dec.']);
  });

  it('closes the form when another application is shown', () => {
    const element = render(application());
    click(element, '.actions button');

    fixture.componentRef.setInput('application', application({ id: 'a2' }));
    fixture.detectChanges();

    expect(form()).toBeNull();
    expect(element.querySelector('.actions')).not.toBeNull();
  });
});
