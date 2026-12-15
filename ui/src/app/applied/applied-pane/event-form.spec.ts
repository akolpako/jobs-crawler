import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Application } from '../../api/application';
import { flushProblem } from '../../api/problem-testing';
import { application } from '../test-data';
import { EventDraft, EventForm } from './event-form';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../../api/write-testing';

const TODAY = '2026-12-01';

const INTERVIEWED = application({
  status: 'interview',
  events: [
    { at: '2026-11-09', status: 'interview', note: 'Recruiter call.' },
    { at: '2026-11-19', status: null, note: 'Technical interview.' },
  ],
  nextStatuses: ['interview', 'offer', 'rejected', 'withdrawn', 'no_response'],
  version: 4,
});

const REJECTED = application({
  status: 'rejected',
  events: [{ at: '2026-11-20', status: 'rejected', note: null }],
  nextStatuses: [],
});

describe('EventForm', () => {
  let fixture: ComponentFixture<EventForm>;
  let element: HTMLElement;
  let http: HttpTestingController;
  let said: string[];
  let stale: number;
  let cancelled: number;

  async function render(
    shown: Application,
    preset: Partial<EventDraft> | null = null,
  ): Promise<void> {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(EventForm);
    fixture.componentRef.setInput('application', shown);
    fixture.componentRef.setInput('today', TODAY);
    fixture.componentRef.setInput('preset', preset);
    said = [];
    stale = 0;
    cancelled = 0;
    fixture.componentInstance.added.subscribe((text) => said.push(text));
    fixture.componentInstance.stale.subscribe(() => stale++);
    fixture.componentInstance.cancelled.subscribe(() => cancelled++);
    element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  }

  function select(): HTMLSelectElement {
    return element.querySelector('select')!;
  }

  function day(): HTMLInputElement {
    return element.querySelector('app-day-field input')!;
  }

  async function typeDay(text: string): Promise<void> {
    day().value = text;
    day().dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  function hint(): string | null | undefined {
    return element.querySelector('.form-head app-status-icon')?.textContent?.trim();
  }

  function addButton(): HTMLButtonElement {
    return element.querySelector('button[type=submit]')!;
  }

  function optionTexts(): string[] {
    return [...select().options].map((option) => option.textContent?.trim() ?? '');
  }

  async function choose(status: string): Promise<void> {
    select().value = status;
    select().dispatchEvent(new Event('change'));
    select().dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function type(note: string): Promise<void> {
    const area = element.querySelector('textarea')!;
    area.value = note;
    area.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function submit(): Promise<void> {
    element.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    await fixture.whenStable();
  }

  function patch() {
    return http.expectOne({ method: 'PATCH', url: `/api/applications/${INTERVIEWED.id}` });
  }

  async function answered(): Promise<void> {
    await fixture.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  function errorText(): string | undefined {
    return element.querySelector('.notice-error')?.textContent?.trim();
  }

  it('sends one request for two presses, keeps the focus on Add and the note after a refusal', async () => {
    await render(INTERVIEWED);
    await type('Call on Friday.');
    addButton().focus();

    const last = await expectOneRequestPerPress({
      http,
      request: { method: 'PATCH', url: `/api/applications/${INTERVIEWED.id}` },
      press: () => addButton().click(),
      settle: async () => {
        await answered();
        await vi.waitFor(() => expectIdle(addButton()));
      },
    });
    fixture.detectChanges();

    expectBusy(addButton());
    expect(document.activeElement).toBe(addButton());
    expect(element.querySelector('textarea')!.value).toBe('Call on Friday.');
    last.flush(INTERVIEWED);
    await answered();
  });

  it('offers a note and the next statuses, the current one again', async () => {
    await render(INTERVIEWED);

    expect(optionTexts()).toEqual([
      'Note only',
      'Interview, again',
      'Offer',
      'Rejected',
      'Withdrawn',
      'No answer',
    ]);
    expect(element.querySelector('#event-form-title')?.textContent).toBe('Add event');
    expect(addButton().textContent?.trim()).toBe('Add event');
    expect(hint()).toBe('Events cannot be removed. A planned interview is a note of today.');
  });

  it('offers only a note once the status is final', async () => {
    await render(REJECTED);

    expect(optionTexts()).toEqual(['Note only']);
    expect(element.querySelector('#event-form-title')?.textContent).toBe('Add note');
    expect(addButton().textContent?.trim()).toBe('Add note');
    expect(hint()).toBe('A note does not change the status.');
  });

  it('dates a note today by default, written as the app writes days', async () => {
    await render(INTERVIEWED);

    expect(day().value).toBe('1 Dec');
  });

  it.each([
    ['yesterday', '2026-11-30'],
    ['6 Nov', '2026-11-06'],
  ])('takes "%s" for a note', async (text, at) => {
    await render(INTERVIEWED);
    await type('Called back');

    await typeDay(text);
    await submit();

    expect(patch().request.body.event.at).toBe(at);
  });

  it.each(['5 Nov', '2 Dec', 'soon'])('refuses "%s" for a note', async (text) => {
    await render(INTERVIEWED);
    await type('Called back');

    await typeDay(text);

    expect(day().getAttribute('aria-invalid')).toBe('true');
    expect(addButton().disabled).toBe(true);
  });

  it('dates a status change from the last change of status', async () => {
    await render(INTERVIEWED);
    await choose('offer');

    await typeDay('8 Nov');
    expect(addButton().disabled).toBe(true);
    await typeDay('9 Nov');
    expect(addButton().disabled).toBe(false);
  });

  it('waits for a status or a note, and counts the note', async () => {
    await render(INTERVIEWED);
    expect(addButton().disabled).toBe(true);

    await type('  ');
    expect(addButton().disabled).toBe(true);
    await type('Second round');
    expect(addButton().disabled).toBe(false);
    expect(element.querySelector('.count')).toBeNull();
    await type('x'.repeat(400));
    expect(element.querySelector('.count')?.textContent).toBe('400 / 500');

    await type('');
    await choose('offer');
    expect(addButton().disabled).toBe(false);
  });

  it('starts with the preset of a reminder', async () => {
    await render(INTERVIEWED, {
      status: 'no_response',
      note: 'No response 18 days after the follow-up',
    });

    expect(select().value).toBe('no_response');
    expect(element.querySelector('textarea')?.value).toBe(
      'No response 18 days after the follow-up',
    );
  });

  it('sends the event with the version read and says what was added', async () => {
    await render(INTERVIEWED);
    await choose('offer');
    await type(' CHF 160k ');

    await submit();
    const request = patch();
    expect(request.request.body).toEqual({
      version: 4,
      event: { at: TODAY, status: 'offer', note: 'CHF 160k' },
    });
    request.flush(INTERVIEWED);
    await answered();

    expect(said).toEqual(['Added: Offer, 1 Dec.']);
  });

  it('sends a note without a status', async () => {
    await render(INTERVIEWED);
    await type('Called back');

    await submit();
    const request = patch();
    expect(request.request.body.event).toEqual({ at: TODAY, status: null, note: 'Called back' });
    request.flush(INTERVIEWED);
    await answered();

    expect(said).toEqual(['Note added, 1 Dec.']);
  });

  it.each(['rejected', 'withdrawn'])(
    'asks before %s and sends nothing on Cancel',
    async (status) => {
      await render(INTERVIEWED);
      await choose(status);

      await submit();
      const dialog = element.querySelector('app-confirm dialog');
      expect(dialog?.querySelector('h2')?.textContent).toBe(`Mark as ${status}?`);
      expect(dialog?.querySelector('p')?.textContent).toBe(
        `Senior Software Engineer at BRISAGO AG becomes ${status}. That is final: afterwards only notes can be added.`,
      );
      expect(dialog?.querySelectorAll('button')[1]?.textContent?.trim()).toBe(`Mark ${status}`);
      dialog?.querySelector<HTMLButtonElement>('button')?.click();
      await fixture.whenStable();

      http.expectNone({ method: 'PATCH' });
      expect(element.querySelector('app-confirm')).toBeNull();
    },
  );

  it('sends a final status once the question is answered', async () => {
    await render(INTERVIEWED);
    await choose('rejected');
    await submit();

    element.querySelectorAll<HTMLButtonElement>('app-confirm button')[1].click();
    await fixture.whenStable();
    patch().flush(INTERVIEWED);
    await answered();

    expect(said).toEqual(['Added: Rejected, 1 Dec.']);
  });

  it('does not ask before a status that is not final', async () => {
    await render(INTERVIEWED);
    await choose('offer');

    await submit();

    expect(element.querySelector('app-confirm')).toBeNull();
    patch().flush(INTERVIEWED);
  });

  it('shows a 400 in the form and keeps what was typed', async () => {
    await render(INTERVIEWED);
    await type('Planned for Monday');
    await submit();

    flushProblem(patch(), 400, 'An event cannot be after today.');
    await answered();

    expect(errorText()).toBe('An event cannot be after today.');
    expect(element.querySelector('textarea')?.value).toBe('Planned for Monday');
    expect(stale).toBe(0);
    expect(said).toEqual([]);
  });

  it('shows a 409, asks to read again and offers the statuses read again', async () => {
    await render(INTERVIEWED);
    await choose('offer');
    await type('Offer by phone');
    await submit();

    flushProblem(patch(), 409, 'The application changed meanwhile.');
    await answered();
    fixture.componentRef.setInput(
      'application',
      application({
        ...REJECTED,
        version: 5,
      }),
    );
    await fixture.whenStable();

    expect(errorText()).toBe('The application changed meanwhile. Your note is kept.');
    expect(stale).toBe(1);
    expect(optionTexts()).toEqual(['Note only']);
    expect(element.querySelector('textarea')?.value).toBe('Offer by phone');
    expect(addButton().disabled).toBe(false);
  });

  it('closes on Esc', async () => {
    await render(INTERVIEWED);

    element
      .querySelector('form')!
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));

    expect(cancelled).toBe(1);
  });
});
