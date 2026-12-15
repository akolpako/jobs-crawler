import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Application } from '../../api/application';
import { flushProblem } from '../../api/problem-testing';
import { application } from '../test-data';
import { isFullPath, RegisterDialog } from './register-dialog';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../../api/write-testing';

const TODAY = '2026-12-01';
const STORED = application({ id: 'a7', company: 'Arvenholz', role: 'Java Lead', vacancyId: null });

describe('RegisterDialog', () => {
  let fixture: ComponentFixture<RegisterDialog>;
  let element: HTMLElement;
  let http: HttpTestingController;
  let registered: Application[];
  let shown: Application[];
  let closed: number;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RegisterDialog);
    fixture.componentRef.setInput('today', TODAY);
    registered = [];
    shown = [];
    closed = 0;
    fixture.componentInstance.registered.subscribe((app) => registered.push(app));
    fixture.componentInstance.shown.subscribe((app) => shown.push(app));
    fixture.componentInstance.closed.subscribe(() => closed++);
    element = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  function field(label: string): HTMLInputElement {
    const found = [...element.querySelectorAll('label')].find((each) =>
      each.querySelector('.field-label')?.textContent?.trim().startsWith(label),
    );
    return found!.querySelector('input')!;
  }

  async function type(input: HTMLInputElement, value: string): Promise<void> {
    input.value = value;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function fill(): Promise<void> {
    await type(field('Company'), ' Arvenholz ');
    await type(field('Role'), 'Java Lead');
  }

  function registerButton(): HTMLButtonElement {
    return element.querySelector('button[type=submit]')!;
  }

  async function send(): Promise<void> {
    element.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    await fixture.whenStable();
  }

  async function answered(): Promise<void> {
    await fixture.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  function post() {
    return http.expectOne({ method: 'POST', url: '/api/applications' });
  }

  it('sends one request for two presses, keeps the focus on Register and the fields after a refusal', async () => {
    await fill();
    registerButton().focus();

    const last = await expectOneRequestPerPress({
      http,
      request: { method: 'POST', url: '/api/applications' },
      press: () => registerButton().click(),
      settle: async () => {
        await answered();
        await vi.waitFor(() => expectIdle(registerButton()));
      },
    });
    fixture.detectChanges();

    expectBusy(registerButton());
    expect(document.activeElement).toBe(registerButton());
    expect(field('Company').value).toBe(' Arvenholz ');
    last.flush(STORED, { status: 201, statusText: 'Created' });
    await answered();
  });

  it('opens modal with the focus on the company and today as the day applied', () => {
    const dialog = element.querySelector('dialog')!;

    expect(dialog.hasAttribute('open')).toBe(true);
    expect(dialog.getAttribute('aria-labelledby')).toBe('register-title');
    expect(document.activeElement).toBe(field('Company'));
    expect(field('Applied').value).toBe('1 Dec');
    expect(element.querySelector('details')?.open).toBe(false);
  });

  it('waits for a company and a role', async () => {
    expect(registerButton().disabled).toBe(true);
    await type(field('Company'), 'Arvenholz');
    expect(registerButton().disabled).toBe(true);

    await type(field('Role'), 'Java Lead');

    expect(registerButton().disabled).toBe(false);
  });

  it('waits for a day up to today', async () => {
    await fill();

    await type(field('Applied'), 'tomorrow');

    expect(field('Applied').getAttribute('aria-invalid')).toBe('true');
    expect(registerButton().disabled).toBe(true);
  });

  it('sends what is filled, nothing for what is not, and the files with a path', async () => {
    await fill();
    await type(field('Applied'), '28 Nov');
    await type(field('Salary'), 'CHF 140k');
    await type(field('Note'), '/Users/me/Arvenholz.md');
    const paths = () => [...element.querySelectorAll<HTMLInputElement>('.filerow .path')];
    await type(paths()[0], '/Users/me/CV.pdf');
    element.querySelector<HTMLButtonElement>('.add')!.click();
    await fixture.whenStable();

    await send();
    const request = post();

    expect(request.request.body).toEqual({
      company: 'Arvenholz',
      role: 'Java Lead',
      link: null,
      appliedAt: '2026-11-28',
      channel: null,
      salary: 'CHF 140k',
      notePath: '/Users/me/Arvenholz.md',
      files: [{ kind: 'cv', path: '/Users/me/CV.pdf' }],
    });
    request.flush(STORED, { status: 201, statusText: 'Created' });
  });

  it('removes a file and changes its kind', async () => {
    await fill();
    element.querySelector<HTMLButtonElement>('.add')!.click();
    await fixture.whenStable();
    const rows = () => [...element.querySelectorAll('.filerow')];
    await type(rows()[1].querySelector('input')!, '/Users/me/Letter.pdf');
    const kind = rows()[1].querySelector('select')!;
    kind.value = 'letter';
    kind.dispatchEvent(new Event('change'));
    rows()[0].querySelector('button')!.click();
    await fixture.whenStable();

    await send();
    const request = post();

    expect(request.request.body.files).toEqual([{ kind: 'letter', path: '/Users/me/Letter.pdf' }]);
    request.flush(STORED, { status: 201, statusText: 'Created' });
  });

  it('hands over a new application on 201', async () => {
    await fill();
    await send();

    post().flush(STORED, { status: 201, statusText: 'Created' });
    await answered();

    expect(registered).toEqual([STORED]);
    expect(element.querySelector('[role=status]')).toBeNull();
  });

  it('names the application stored already on 200 and shows it on request', async () => {
    await fill();
    await send();

    post().flush(STORED, { status: 200, statusText: 'OK' });
    await answered();

    expect(registered).toEqual([]);
    expect(element.querySelector('.stored > span')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Stored already: Arvenholz, Java Lead, applied 6 Nov.',
    );
    element.querySelector<HTMLButtonElement>('.stored button')!.click();
    expect(shown).toEqual([STORED]);
  });

  it('refuses a relative note path without asking the server', async () => {
    await fill();
    await type(field('Note'), 'notes/Arvenholz.md');

    await send();

    http.expectNone({ method: 'POST', url: '/api/applications' });
    expect(element.querySelector('.notice-error')?.textContent?.trim()).toBe(
      'Not a full path: notes/Arvenholz.md. Start it with / or a drive letter, such as C:\\.',
    );
  });

  it('refuses a relative file path without asking the server', async () => {
    await fill();
    await type(element.querySelector<HTMLInputElement>('.filerow .path')!, 'relative/letter.pdf');

    await send();

    http.expectNone({ method: 'POST', url: '/api/applications' });
    expect(element.querySelector('.notice-error')?.textContent).toContain('relative/letter.pdf');
  });

  it.each(['/Users/me/CV.pdf', 'C:\\Users\\me\\CV.pdf', 'c:/Users/me/CV.pdf'])(
    'takes %s as a full path',
    (path) => {
      expect(isFullPath(path)).toBe(true);
    },
  );

  it.each(['relative/letter.pdf', '~/CV.pdf', 'C:CV.pdf', './CV.pdf'])(
    'does not take %s as a full path',
    (path) => {
      expect(isFullPath(path)).toBe(false);
    },
  );

  it('shows a 400 in the dialog and keeps what was typed', async () => {
    await fill();
    await send();

    flushProblem(post(), 400, 'The day sent cannot be after today.');
    await answered();

    expect(element.querySelector('.notice-error')?.textContent?.trim()).toBe(
      'The day sent cannot be after today.',
    );
    expect(field('Role').value).toBe('Java Lead');
    expect(registered).toEqual([]);
  });

  it('closes on Cancel and when the browser cancels it', async () => {
    element.querySelector<HTMLButtonElement>('.foot button')!.click();
    element.querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true }));

    expect(closed).toBe(2);
  });
});
