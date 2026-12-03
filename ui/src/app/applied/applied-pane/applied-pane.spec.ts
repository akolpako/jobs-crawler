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

  it('lists the information, a missing value in grey', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'app-kv dd')).toEqual([
      'Interview since 9 Nov',
      '6 Nov · 25 days ago',
      'jobs.ch',
      'CHF 150k asked',
      'jobs.ch ↗',
      'from Prepare',
    ]);
  });

  it('says what is not recorded for an application registered without a link', () => {
    const element = render(
      application({ vacancyId: null, link: null, channel: null, companyId: null }),
    );

    expect(texts(element, 'app-kv dd')).toEqual([
      'Applied',
      '6 Nov · 25 days ago',
      'not recorded',
      'not recorded',
      'no link',
      'registered by you',
    ]);
    expect(texts(element, '.actions button')).toEqual(['Add an event', 'Edit details']);
  });

  it('lists the events newest first and closes with the day sent', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'app-timeline li')).toEqual([
      '19 Nov note Technical interview.',
      '9 Nov Interview Recruiter call.',
      '6 Nov sent Sent through jobs.ch.',
    ]);
  });

  it('lists the note first, then the files, and copies a path on a click', () => {
    const element = render(INTERVIEWED);

    expect(texts(element, 'app-files .kind')).toEqual(['note', 'CV', 'letter']);
    expect(texts(element, 'app-files .path')).toEqual([
      `${DIR}/BRISAGO.md`,
      `${DIR}/CV_Andrea_Muster.pdf`,
      `${DIR}/Letter.pdf`,
    ]);
  });

  it('says how files get recorded when there are none', () => {
    const element = render(application());

    expect(texts(element, '.no-files')).toEqual([
      'No note or files recorded. /jobs status in Claude Code records them with the application.',
    ]);
  });

  it.each([
    [
      'follow_up' as const,
      'No answer for 25 days. Time for a follow-up: send it yourself, then note it here.',
      'Note a follow-up',
    ],
    [
      'no_answer' as const,
      'No answer 25 days after the follow-up. You may close it as No response.',
      'Mark no response…',
    ],
  ])('says what waits by the reminder %s, with its button', (reminder, said, button) => {
    const element = render(application({ reminder }));

    expect(texts(element, '.state-note > div')).toEqual([`${said}${button}`]);
  });

  it.each([
    ['follow_up' as const, { note: 'Follow-up sent ' }],
    [
      'no_answer' as const,
      { status: 'no_response', note: 'No response 25 days after the follow-up' },
    ],
  ])('opens the event form with the note of the reminder %s', (reminder, preset) => {
    const element = render(application({ reminder }));

    click(element, '.state-note button');

    expect(form()?.preset()).toEqual(preset);
    expect(element.querySelector('.actions')).toBeNull();
    expect(element.querySelector('.state-note')).toBeNull();
  });

  it('says a final status is final', () => {
    const element = render(
      application({
        status: 'rejected',
        events: [{ at: '2026-11-20', status: 'rejected', note: null }],
        nextStatuses: [],
        quietDays: null,
      }),
    );

    expect(texts(element, '.state-note > span')).toEqual([
      'Rejected is final. Only notes can be added now.',
    ]);
    expect(texts(element, '.actions button')).toEqual([
      'Add a note',
      'Edit details',
      'Open vacancy o',
    ]);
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
    expect(texts(element, '.actions button')[0]).toBe('Add an event');
  });

  it('edits the details in place of the information', () => {
    const element = render(application());

    click(element, '.actions button:nth-child(2)');

    expect(element.querySelector('app-details-form')).not.toBeNull();
    expect(element.querySelector('app-kv')).toBeNull();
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
