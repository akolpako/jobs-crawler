import {
  HttpTestingController,
  provideHttpClientTesting,
  TestRequest,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { flushProblem } from '../../api/problem-testing';
import { RunRequests } from '../../api/run';
import { at, nextAttempt, request, runRequests } from '../test-data';
import { REQUESTS_POLL_MS, RunRequestsDialog } from './run-requests-dialog';

const DOWN = { status: 503, statusText: 'Down' };
const SERVER_FAILED = 'The server failed; its log says why.';

describe('RunRequestsDialog', () => {
  let fixture: ComponentFixture<RunRequestsDialog>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RunRequestsDialog);
    fixture.componentRef.setInput('runId', 'r1');
    fixture.componentRef.setInput('source', 'LinkedIn');
    element = fixture.nativeElement;
    document.body.append(element);
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture.destroy();
    http.verify();
    element.remove();
    vi.useRealTimers();
  });

  const text = (selector: string) =>
    element.querySelector(selector)?.textContent?.replace(/\s+/g, ' ').trim();
  const rows = () => [...element.querySelectorAll('li')];
  const read = (page = 0) => http.expectOne(`/api/runs/r1/requests?page=${page}`);

  async function settle(ms = 0): Promise<void> {
    await vi.advanceTimersByTimeAsync(ms);
    fixture.detectChanges();
    await vi.advanceTimersByTimeAsync(0);
    fixture.detectChanges();
  }

  async function answer(body: RunRequests, asked: TestRequest = read()): Promise<void> {
    asked.flush(body);
    await settle();
  }

  async function fail(asked: TestRequest = read()): Promise<void> {
    asked.flush(null, DOWN);
    await settle();
  }

  it('says that it reads, with the focus on Close', () => {
    expect(text('.state')).toBe('Loading…');
    expect(document.activeElement?.textContent).toBe('Close');
    read();
  });

  describe('of a run that goes', () => {
    it.each([
      ['throttled', 'Pause of 2 min: LinkedIn answered “too many requests”.'],
      ['unavailable', 'Pause of 2 min: LinkedIn failed or did not answer.'],
      ['pause', 'Pause of 2 min between requests.'],
    ] as const)('says how long the pause is, why and until when: %s', async (reason, why) => {
      await answer(runRequests([request()], { next: nextAttempt({ reason }) }));

      expect(text('[role=status]')).toBe(`${why} Attempt 3 at 14:03:00`);
      expect(text('.left')).toBe(', in 1 min 36 s');
      expect(text('.next')).toBe('Java, Zurich, page 2');
      expect(text('.wait')).toContain(`Attempt 3 at 14:03:00, in 1 min 36 s`);
    });

    it.each([
      [7, 'Pause of 7 s between requests.'],
      [155, 'Pause of 2 min 35 s between requests.'],
      [180, 'Pause of 3 min between requests.'],
    ])('names a pause of %s seconds in minutes and seconds', async (pauseSeconds, why) => {
      const next = nextAttempt({ reason: 'pause', pauseSeconds, secondsLeft: pauseSeconds });

      await answer(runRequests([request()], { next }));

      expect(text('.why')).toBe(why);
    });

    it.each([
      ['throttled', 'Pause: LinkedIn answered “too many requests”.'],
      ['unavailable', 'Pause: LinkedIn failed or did not answer.'],
      ['pause', 'Pause between requests.'],
    ] as const)('names a pause of unknown length without one: %s', async (reason, why) => {
      const next = nextAttempt({ reason, pauseSeconds: null });

      await answer(runRequests([request()], { next }));

      expect(text('.why')).toBe(why);
    });

    it('counts down by itself and leaves the announced words alone', async () => {
      await answer(runRequests([request()], { next: nextAttempt() }));
      const announced = element.querySelector('[role=status]')!;
      const words = announced.textContent;

      await settle(1000);

      expect(text('.left')).toBe(', in 1 min 35 s');
      expect(element.querySelector('[role=status]')).toBe(announced);
      expect(announced.textContent).toBe(words);
    });

    it('counts from the seconds of the server, whatever the clock of the browser says', async () => {
      vi.setSystemTime(new Date(at(9)));

      await answer(runRequests([request()], { next: nextAttempt({ secondsLeft: 12 }) }));

      expect(text('.left')).toBe(', in 12 s');
    });

    it('never counts up on a later answer about the same attempt', async () => {
      await answer(runRequests([request()], { next: nextAttempt({ secondsLeft: 12 }) }));
      await settle(REQUESTS_POLL_MS);

      await answer(runRequests([request()], { next: nextAttempt({ secondsLeft: 11 }) }));

      expect(text('.left')).toBe(', in 10 s');
    });

    it('says only that it asks once the time is up, with no word of a pause', async () => {
      await answer(runRequests([request()], { next: nextAttempt({ secondsLeft: 1 }) }));

      await settle(1000);

      expect(text('.wait')).toBe('Asking nowJava, Zurich, page 2');
      expect(element.querySelector('.left')).toBeNull();
      expect(text('[role=status]')).toBe('');
    });

    it('says that the next request is prepared while none is planned', async () => {
      await answer(runRequests([]));

      expect(text('.wait')).toBe('Preparing the next request');
      expect(text('.state')).toBe('No request has gone out yet.');
    });

    it('reads again every two seconds and redraws only what is new', async () => {
      await answer(runRequests([request()]));
      const [first] = rows();
      const list = element.querySelector<HTMLElement>('.list')!;
      list.focus();

      await settle(REQUESTS_POLL_MS - 1);
      http.expectNone(() => true);
      await settle(1);
      await answer(runRequests([request({ n: 2 }), request()]));

      expect(rows()).toHaveLength(2);
      expect(rows()[1]).toBe(first);
      expect(document.activeElement).toBe(list);
    });

    it('drops the line on top and stops reading when the run ends', async () => {
      await answer(runRequests([request()], { next: nextAttempt() }));
      await settle(REQUESTS_POLL_MS);

      await answer(runRequests([request()], { status: 'ok', finishedAt: at(15) }));
      await settle(10 * REQUESTS_POLL_MS);

      expect(element.querySelector('.wait')).toBeNull();
      expect(rows()).toHaveLength(1);
    });

    it('stops reading when it is closed', async () => {
      await answer(runRequests([request()]));

      fixture.destroy();
      await vi.advanceTimersByTimeAsync(10 * REQUESTS_POLL_MS);

      http.expectNone(() => true);
    });

    it('keeps the list over a failed read and recovers by itself', async () => {
      await answer(runRequests([request()], { next: nextAttempt() }));
      await settle(REQUESTS_POLL_MS);
      await fail();

      expect(text('app-load-problem .text')).toBe(SERVER_FAILED);
      expect(element.querySelector('.wait')).toBeNull();
      expect(rows()).toHaveLength(1);

      await settle(REQUESTS_POLL_MS);
      expect(text('app-load-problem .text')).toBe(SERVER_FAILED);
      await answer(runRequests([request()], { next: nextAttempt() }));

      expect(element.querySelector('app-load-problem')).toBeNull();
      expect(element.querySelector('.wait')).not.toBeNull();
    });
  });

  describe('of a run that ended', () => {
    it('shows the list only', async () => {
      await answer(runRequests([request({ n: 2 }), request()], { status: 'ok' }));

      expect(element.querySelector('.wait')).toBeNull();
      expect(text('li')).toContain('Java, Zurich, page 2');
      expect(element.querySelector('app-pager')).toBeNull();
    });

    it.each([
      [17, 'The requests of this run were not recorded.'],
      [null, 'The requests of this run were not recorded.'],
      [0, 'This run sent no request.'],
    ])('says why the list is empty when it counted %s requests', async (sent, words) => {
      fixture.componentRef.setInput('sent', sent);

      await answer(runRequests([], { status: 'ok' }));

      expect(text('.state')).toBe(words);
    });
  });

  it('says that there is no such run and does not ask again', async () => {
    flushProblem(read(), 404, 'Unknown run: r1');
    await settle(10 * REQUESTS_POLL_MS);

    expect(text('.state')).toBe('There is no such run.');
    expect(element.querySelector('app-load-problem')).toBeNull();
  });

  it('says that the read failed, and Retry reads again and leaves the focus in the window', async () => {
    await fail();
    expect(text('app-load-problem .text')).toBe(SERVER_FAILED);
    expect(element.querySelector('.state')).toBeNull();

    const retry = element.querySelector<HTMLButtonElement>('app-load-problem button')!;
    retry.focus();
    retry.click();
    await settle();
    await answer(runRequests([request()], { status: 'ok' }));
    await settle();

    expect(rows()).toHaveLength(1);
    expect(document.activeElement?.textContent).toBe('Close');
  });

  it('reaches the requests past the first hundred', async () => {
    const page = (n: number) => ({
      items: [request({ n: 230 - 100 * n })],
      page: n,
      size: 100,
      total: 230,
    });
    await answer(runRequests([], { status: 'ok', requests: page(0) }));
    expect(text('app-pager span')).toBe('1–100 of 230');

    element.querySelectorAll<HTMLButtonElement>('app-pager button')[1].click();
    await settle();
    expect(rows()).toHaveLength(1);
    expect(document.activeElement).toBe(element.querySelector('.list'));
    await answer(runRequests([], { status: 'ok', requests: page(1) }), read(1));

    expect(text('app-pager span')).toBe('101–200 of 230');
  });

  it('closes on Esc and on Close', () => {
    const closed = vi.fn();
    fixture.componentInstance.closed.subscribe(closed);

    element.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true }));
    element.querySelector<HTMLButtonElement>('header button')!.click();

    expect(closed).toHaveBeenCalledTimes(2);
    read();
  });

  it('does not name a source it does not know', async () => {
    fixture.componentRef.setInput('source', null);

    await answer(runRequests([request()], { next: nextAttempt() }));

    expect(text('h2')).toBe('Requests of a run');
    expect(text('[role=status]')).toContain('The site answered “too many requests”.');
  });
});
