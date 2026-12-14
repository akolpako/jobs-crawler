import { HttpParams } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { ApplicationPage } from '../api/application';
import { SEARCH_DEBOUNCE_MS } from '../collect/raw-page';
import { By } from '@angular/platform-browser';
import { AppliedPane } from './applied-pane/applied-pane';
import { AppliedPage } from './applied-page';
import { RegisterDialog } from './register-dialog/register-dialog';
import { application, applicationPage } from './test-data';

const OPEN = Array.from({ length: 77 }, (_, n) =>
  application({ id: `a${n}`, role: `Engineer ${n}`, vacancyId: `v${n}` }),
);
const COUNTS = { open: 77, follow_up: 0, closed: 3, all: 80 };

/** What the fake server answers for the parameters of one request; `null` for a failure. */
type Answer = (params: HttpParams) => ApplicationPage | null;

/** Pages of 50 of the Open segment; `around` finds the page that holds the application. */
function openPages(params: HttpParams): ApplicationPage {
  const around = params.get('around');
  const at = around ? OPEN.findIndex((item) => item.id === around) : -1;
  const page = at >= 0 ? Math.floor(at / 50) : Number(params.get('page') ?? 0);
  return applicationPage(OPEN.slice(page * 50, page * 50 + 50), {
    page,
    total: OPEN.length,
    counts: COUNTS,
    selected: at >= 0 ? around : null,
  });
}

describe('AppliedPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;
  let asked: string[];
  let answer: Answer;

  async function open(url: string, serve: Answer = openPages): Promise<void> {
    asked = [];
    answer = serve;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [
            { path: 'applied', component: AppliedPage },
            { path: 'prepare', children: [] },
            { path: 'vacancy/:id', children: [] },
          ],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    await settle();
    element = harness.routeNativeElement as HTMLElement;
  }

  async function settle(): Promise<void> {
    for (let round = 0; round < 6; round++) {
      harness.detectChanges();
      TestBed.tick();
      await new Promise((resolve) => setTimeout(resolve));
      for (const read of http.match({ method: 'GET' }).filter((r) => !r.cancelled)) {
        if (read.request.url === '/api/settings') {
          read.flush({ schedule: { zone: 'Europe/Zurich' } });
          continue;
        }
        asked.push(read.request.params.toString());
        const found = answer(read.request.params);
        if (found) read.flush(found);
        else read.flush(null, { status: 503, statusText: 'Down' });
      }
    }
    harness.detectChanges();
  }

  function texts(selector: string): string[] {
    return [...element.querySelectorAll(selector)].map(
      (el) => el.textContent?.replace(/\s+/g, ' ').trim() ?? '',
    );
  }

  function buttonNamed(label: string): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('button')].find((b) =>
      b.textContent?.replace(/\s+/g, ' ').trim().startsWith(label),
    )!;
  }

  function segmentHint(label: string): string | null {
    const segment = [...element.querySelectorAll('app-toolbar .seg button')].find((button) =>
      button.textContent?.trim().startsWith(label),
    );
    return segment!.getAttribute('aria-description');
  }

  async function click(label: string): Promise<void> {
    buttonNamed(label).click();
    await settle();
  }

  async function press(key: string): Promise<void> {
    document.body.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
    await settle();
  }

  function url(): string {
    return TestBed.inject(Router).url;
  }

  afterEach(() => http.verify());

  it('opens Open on its first page with the counts in the segments and the pager', async () => {
    await open('/applied');

    expect(asked).toEqual(['segment=open&page=0']);
    expect(texts('app-toolbar .seg button')).toEqual([
      'Open 77',
      'Follow up 0',
      'Closed 3',
      'All 80',
    ]);
    expect(element.querySelector('app-toolbar .seg button')?.getAttribute('aria-description')).toBe(
      'Applied: 4, Interview: 1, Offer: 1',
    );
    expect(element.querySelectorAll('app-data-table tbody tr')).toHaveLength(50);
    expect(texts('app-pager .dt-foot > span:first-child')).toEqual(['1–50 of 77']);
    expect(texts('tr.is-current .role')).toEqual(['Engineer 0']);
    expect(texts('app-applied-pane h3')).toEqual(['Engineer 0']);
  });

  it('turns the page from its first row and drops the selection from the address', async () => {
    await open('/applied?id=a3');

    await click('Next');

    expect(asked.at(-1)).toBe('segment=open&page=1');
    expect(texts('app-pager .dt-foot > span:first-child')).toEqual(['51–77 of 77']);
    expect(texts('tr.is-current .role')).toEqual(['Engineer 50']);
    expect(url()).toBe('/applied');
  });

  it('starts another segment on its first page', async () => {
    await open('/applied');
    await click('Next');

    await click('Closed');

    expect(asked.at(-1)).toBe('segment=closed&page=0');
  });

  it('searches on the server after a pause, from the first page', async () => {
    await open('/applied');
    await click('Next');
    const field = element.querySelector('app-toolbar input') as HTMLInputElement;

    field.value = 'brisago';
    field.dispatchEvent(new Event('input'));
    await settle();
    const before = asked.length;
    await new Promise((resolve) => setTimeout(resolve, SEARCH_DEBOUNCE_MS + 50));
    await settle();

    expect(asked.slice(before)).toEqual(['segment=open&q=brisago&page=0']);
  });

  it('opens an application of the address on the page that holds it', async () => {
    await open('/applied?id=a60');

    expect(asked).toEqual(['segment=open&around=a60']);
    expect(texts('tr.is-current .role')).toEqual(['Engineer 60']);
    expect(texts('app-pager .dt-foot > span:first-child')).toEqual(['51–77 of 77']);
    expect(url()).toBe('/applied?id=a60');
  });

  it('follows the segment and search the server used to show the application', async () => {
    const closed = application({ id: 'c1', role: 'Rejected role', status: 'rejected' });
    await open('/applied?id=c1', () =>
      applicationPage([closed], { segment: 'all', q: null, selected: 'c1', counts: COUNTS }),
    );

    expect(texts('app-toolbar .seg button[aria-pressed="true"]')).toEqual(['All 80']);
    expect(texts('tr.is-current .role')).toEqual(['Rejected role']);
  });

  it('shows the application of a vacancy from Prepare and puts its id into the address', async () => {
    await open('/applied?vacancy=v61', (params) =>
      openPages(
        new HttpParams({ fromObject: { around: `a${params.get('aroundVacancy')!.slice(1)}` } }),
      ),
    );

    expect(asked).toEqual(['segment=open&aroundVacancy=v61']);
    expect(url()).toBe('/applied?id=a61');
    expect(texts('tr.is-current .role')).toEqual(['Engineer 61']);
  });

  it('opens the list as usual for an unknown application, asking once', async () => {
    await open('/applied?id=gone');

    expect(asked).toEqual(['segment=open&around=gone']);
    expect(texts('tr.is-current .role')).toEqual(['Engineer 0']);
  });

  it('prints a row in words that differ from the default', async () => {
    await open('/applied', () =>
      applicationPage(
        [
          application({ id: 'q', role: 'Quiet one', quietDays: 25 }),
          application({
            id: 'i',
            role: 'Interviewed',
            status: 'interview',
            events: [{ at: '2026-11-09', status: 'interview', note: 'Recruiter call.' }],
            quietDays: 3,
            reminder: null,
          }),
          application({ id: 'f', role: 'To follow up', reminder: 'follow_up', quietDays: 25 }),
        ],
        { counts: COUNTS },
      ),
    );

    expect(texts('app-data-table th')).toEqual([
      'Application',
      'Applied',
      'Status',
      'Last activity',
    ]);
    expect(texts('app-data-table tbody tr td:nth-child(3)')).toEqual([
      '',
      'Interview',
      'Follow up',
    ]);
    expect(texts('app-data-table tbody tr td:nth-child(4)')).toEqual([
      'no news for 25 days',
      'Recruiter call.9 Nov · no news for 3 days',
      '',
    ]);
  });

  it('is one Tab stop and moves with the arrows', async () => {
    await open('/applied');
    const rows = () => [...element.querySelectorAll<HTMLElement>('app-data-table tbody tr')];

    expect(rows().filter((row) => row.tabIndex === 0)).toHaveLength(1);
    rows()[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true }));
    await settle();

    expect(url()).toBe('/applied?id=a1');
    expect(rows()[1].tabIndex).toBe(0);
    expect(rows()[0].tabIndex).toBe(-1);
  });

  it('moves with j and k within the page and opens the vacancy with o', async () => {
    await open('/applied');

    await press('j');
    await press('j');
    await press('k');
    expect(url()).toBe('/applied?id=a1');

    await press('o');
    expect(url()).toBe('/vacancy/v1');
  });

  it('selects a row by a click', async () => {
    await open('/applied');

    (element.querySelectorAll('app-data-table tbody tr')[2] as HTMLElement).click();
    await settle();

    expect(url()).toBe('/applied?id=a2');
    expect(texts('app-applied-pane h3')).toEqual(['Engineer 2']);
    expect(asked).toEqual(['segment=open&page=0']);
  });

  it('says nothing was applied yet and leads to Prepare, without a pane', async () => {
    await open('/applied', () =>
      applicationPage([], { counts: { open: 0, follow_up: 0, closed: 0, all: 0 } }),
    );

    expect(texts('app-empty-state h3')).toEqual(['Nothing applied yet']);
    expect(element.querySelector('app-toolbar')).toBeNull();
    expect(element.querySelector('app-applied-pane')).toBeNull();
    expect(element.querySelector('.sheet')?.classList).toContain('no-pane');
    expect(texts('app-empty-state button')).toEqual(['Go to Prepare']);

    await click('Go to Prepare');
    expect(url()).toBe('/prepare');
  });

  it('tells in the bubble of Follow up what waits for what, whatever is searched', async () => {
    await open('/applied', () =>
      applicationPage([], {
        q: 'brisago',
        counts: { ...COUNTS, follow_up: 3 },
        reminders: { follow_up: 2, no_answer: 1 },
      }),
    );

    expect(segmentHint('Follow up')).toBe('To follow up: 2, No answer after a follow-up: 1');
  });

  it('gives Follow up no bubble when nothing waits', async () => {
    await open('/applied', () =>
      applicationPage([], { counts: COUNTS, reminders: { follow_up: 0, no_answer: 0 } }),
    );

    expect(segmentHint('Follow up')).toBeNull();
  });

  it('says what an empty segment waits for', async () => {
    await open('/applied', () => applicationPage([], { segment: 'follow_up', counts: COUNTS }));
    await click('Follow up');

    expect(texts('app-empty-state h3')).toEqual(['Nothing to follow up']);
    expect(texts('app-empty-state p')).toEqual([
      'An application waits for a follow-up after 14 quiet days.',
    ]);
  });

  it('says the list did not load and reads it again on Try again', async () => {
    let fail = true;
    await open('/applied', (params) => (fail ? null : openPages(params)));

    expect(texts('app-load-problem .text')).toEqual([
      'The applications did not load. The server failed; its log says why.',
    ]);
    expect(element.querySelector('app-load-problem [role=alert]')).not.toBeNull();
    expect(element.querySelector('.sheet')?.classList).toContain('no-pane');

    fail = false;
    await click('Try again');

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(element.querySelectorAll('app-data-table tbody tr')).toHaveLength(50);
  });

  describe('after a change', () => {
    function pane(): AppliedPane {
      return harness.fixture.debugElement.query(By.directive(AppliedPane))
        .componentInstance as AppliedPane;
    }

    function dialog(): RegisterDialog | null {
      const found = harness.fixture.debugElement.query(By.directive(RegisterDialog));
      return found ? (found.componentInstance as RegisterDialog) : null;
    }

    function underAll(params: HttpParams): ApplicationPage {
      const found = openPages(params);
      return params.has('around') ? { ...found, segment: 'all' } : found;
    }

    it('reads the page that holds the application again, in the segment the server used', async () => {
      await open('/applied', underAll);
      (element.querySelectorAll('app-data-table tbody tr')[3] as HTMLElement).click();
      await settle();

      pane().changed.emit();
      await settle();

      expect(asked.at(-1)).toBe('segment=open&around=a3');
      expect(url()).toBe('/applied?id=a3');
      expect(texts('app-toolbar .seg button[aria-pressed="true"]')).toEqual(['All 80']);
      expect(texts('app-applied-pane h3')).toEqual(['Engineer 3']);
    });

    it('keeps the list and the pane while it reads the page again', async () => {
      await open('/applied?id=a3', (params) => structuredClone(underAll(params)));
      const shown = pane();

      shown.changed.emit();
      harness.detectChanges();
      TestBed.tick();

      expect(texts('app-applied-pane h3')).toEqual(['Engineer 3']);
      expect(element.querySelectorAll('app-data-table tbody tr')).toHaveLength(50);
      await settle();
      expect(pane()).toBe(shown);
    });

    it('reads it again when the first row was shown without an address', async () => {
      await open('/applied');

      pane().changed.emit();
      await settle();

      expect(asked).toEqual(['segment=open&page=0', 'segment=open&around=a0']);
      expect(url()).toBe('/applied?id=a0');
    });

    it('registers from the head and shows the new application on its page', async () => {
      await open('/applied');
      await click('Register an application');

      dialog()?.registered.emit(OPEN[70]);
      await settle();

      expect(dialog()).toBeNull();
      expect(asked.at(-1)).toBe('segment=open&around=a70');
      expect(url()).toBe('/applied?id=a70');
      expect(texts('.line-msg')).toEqual(['Registered: BRISAGO AG, Engineer 70.']);
      expect(texts('tr.is-current .role')).toEqual(['Engineer 70']);
    });

    it('drops the line of a registration when the user moves on', async () => {
      await open('/applied');
      await click('Register an application');
      dialog()?.registered.emit(OPEN[70]);
      await settle();

      await click('Closed');

      expect(element.querySelector('.line-msg')).toBeNull();
    });

    it('shows the application stored already on its page, without the line', async () => {
      await open('/applied');
      await click('Register an application');

      dialog()?.shown.emit(OPEN[60]);
      await settle();

      expect(dialog()).toBeNull();
      expect(asked.at(-1)).toBe('segment=open&around=a60');
      expect(element.querySelector('.line-msg')).toBeNull();
      expect(texts('tr.is-current .role')).toEqual(['Engineer 60']);
    });

    it('closes the registration on Cancel', async () => {
      await open('/applied');
      await click('Register an application');

      dialog()?.closed.emit();
      await settle();

      expect(dialog()).toBeNull();
      expect(asked).toEqual(['segment=open&page=0']);
    });
  });
});
