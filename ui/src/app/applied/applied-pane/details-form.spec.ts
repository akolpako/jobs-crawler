import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Application } from '../../api/application';
import { flushProblem } from '../../api/problem-testing';
import { application } from '../test-data';
import { DetailsForm } from './details-form';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../../api/write-testing';

const TODAY = '2026-12-01';

const WITH_EVENTS = application({
  status: 'interview',
  events: [
    { at: '2026-11-09', status: 'interview', note: null },
    { at: '2026-11-19', status: null, note: 'Technical interview.' },
  ],
  salary: 'CHF 150k',
  version: 3,
});

describe('DetailsForm', () => {
  let fixture: ComponentFixture<DetailsForm>;
  let element: HTMLElement;
  let http: HttpTestingController;
  let saved: number;
  let stale: number;
  let cancelled: number;

  async function render(shown: Application): Promise<void> {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DetailsForm);
    fixture.componentRef.setInput('application', shown);
    fixture.componentRef.setInput('today', TODAY);
    saved = 0;
    stale = 0;
    cancelled = 0;
    fixture.componentInstance.saved.subscribe(() => saved++);
    fixture.componentInstance.stale.subscribe(() => stale++);
    fixture.componentInstance.cancelled.subscribe(() => cancelled++);
    element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  }

  function inputs(): HTMLInputElement[] {
    return [...element.querySelectorAll('input')];
  }

  async function type(at: number, value: string): Promise<void> {
    const field = inputs()[at];
    field.value = value;
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function save(): Promise<void> {
    element.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    await fixture.whenStable();
  }

  async function answered(): Promise<void> {
    await fixture.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  function patch() {
    return http.expectOne({ method: 'PATCH', url: `/api/applications/${WITH_EVENTS.id}` });
  }

  it('starts with the stored day applied, channel and salary', async () => {
    await render(WITH_EVENTS);

    expect(inputs().map((field) => field.value)).toEqual(['6 Nov', 'jobs.ch', 'CHF 150k']);
  });

  it('ends the day applied at the first event', async () => {
    await render(WITH_EVENTS);

    await type(0, '10 Nov');
    expect(inputs()[0].getAttribute('aria-invalid')).toBe('true');
    await type(0, '9 Nov');
    await save();

    expect(patch().request.body.appliedAt).toBe('2026-11-09');
  });

  it('ends the day applied today without events', async () => {
    await render(application());

    await type(0, 'today');
    await save();

    expect(patch().request.body.appliedAt).toBe(TODAY);
  });

  it('saves nothing while the day names no day', async () => {
    await render(application());

    await type(0, 'last week');
    await save();

    http.expectNone({ method: 'PATCH' });
    expect(element.querySelector<HTMLButtonElement>('button[type=submit]')?.disabled).toBe(true);
  });

  it('sends an emptied channel and salary as empty strings', async () => {
    await render(WITH_EVENTS);
    await type(0, '2026-11-05');
    await type(1, '');
    await type(2, '   ');

    await save();
    const request = patch();
    expect(request.request.body).toEqual({
      version: 3,
      appliedAt: '2026-11-05',
      channel: '',
      salary: '',
    });
    request.flush(WITH_EVENTS);
    await answered();

    expect(saved).toBe(1);
  });

  it('sends one request for two presses, keeps the focus on Save and what was typed after a refusal', async () => {
    await render(WITH_EVENTS);
    await type(1, 'A recruiter');
    const button = () => element.querySelector<HTMLButtonElement>('button[type=submit]')!;
    button().focus();

    const last = await expectOneRequestPerPress({
      http,
      request: { method: 'PATCH', url: `/api/applications/${WITH_EVENTS.id}` },
      press: () => button().click(),
      settle: async () => {
        await answered();
        await vi.waitFor(() => expectIdle(button()));
      },
    });
    fixture.detectChanges();

    expectBusy(button());
    expect(document.activeElement).toBe(button());
    expect(inputs()[1].value).toBe('A recruiter');
    last.flush(WITH_EVENTS);
    await answered();
  });

  it('shows a 400 in the form and keeps what was typed', async () => {
    await render(WITH_EVENTS);
    await type(1, 'A recruiter');
    await save();

    flushProblem(patch(), 400, 'The day sent cannot be after the first event.');
    await answered();

    expect(element.querySelector('.notice-error')?.textContent?.trim()).toBe(
      'The day sent cannot be after the first event.',
    );
    expect(inputs()[1].value).toBe('A recruiter');
    expect(saved).toBe(0);
    expect(stale).toBe(0);
  });

  it('shows a 409 and asks to read the application again', async () => {
    await render(WITH_EVENTS);
    await type(1, 'A recruiter');
    await save();

    flushProblem(patch(), 409, 'The application changed meanwhile.');
    await answered();

    expect(element.querySelector('.notice-error')?.textContent?.trim()).toBe(
      'The application changed meanwhile. What you typed is kept.',
    );
    expect(inputs()[1].value).toBe('A recruiter');
    expect(stale).toBe(1);
  });

  it('closes on Esc and on Cancel', async () => {
    await render(WITH_EVENTS);

    element
      .querySelector('form')!
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    element.querySelector<HTMLButtonElement>('button[type=button]')!.click();

    expect(cancelled).toBe(2);
  });
});
