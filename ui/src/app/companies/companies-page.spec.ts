import { ru } from '../i18n/ru';
import {
  HttpTestingController,
  TestRequest,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { company, summary } from '../review/test-data';
import { CompaniesPage, companyMarks } from './companies-page';
import { flushProblem } from '../api/problem-testing';
import { en } from '../i18n/en';
import { NAME_TAKEN } from '../api/problem';
import { questionOnLeaving } from '../routing/unsaved-changes-testing';
import { Confirmation } from '../shared/confirm/confirmation';
import { Question } from '../shared/confirm/question';
import { I18n } from '../i18n/i18n';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../api/write-testing';

const VACANCIES = {
  items: [
    summary({ id: 'v1', role: 'Tech Lead Payments', status: 'new', postedAt: '2026-11-20' }),
    summary({ id: 'v2', role: 'Java Engineer', status: 'rejected', postedAt: null }),
  ],
  page: 0,
  size: 50,
  total: 2,
};

const COMPANIES = [
  company(),
  company({
    id: 'c2',
    name: 'Halden Payments',
    shortBrief: null,
    rating: null,
    blocked: { reason: 'Body leasing' },
    version: 0,
  }),
  company({
    id: 'c3',
    name: 'Rotsee Mobility',
    target: { city: 'Bern', careersUrl: null },
    logo: true,
    version: 1,
  }),
];

describe('CompaniesPage', () => {
  let http: HttpTestingController;
  let harness: RouterTestingHarness;
  let element: HTMLElement;
  let vacancies: object;
  let vacanciesDown = false;
  let runs: object[] = [];
  let runsPending = false;

  async function open(
    url: string,
    companyVacancies: object = VACANCIES,
    answerCompanies: (request: TestRequest) => void = (request) => request.flush(COMPANIES),
  ): Promise<void> {
    vacancies = companyVacancies;
    TestBed.configureTestingModule({
      providers: [
        provideHttpClientTesting(),
        provideRouter(
          [{ path: 'companies', component: CompaniesPage }],
          withComponentInputBinding(),
        ),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    harness = await RouterTestingHarness.create();
    void harness.navigateByUrl(url);
    await vi.waitFor(() => answerCompanies(http.expectOne('/api/companies')));
    await render();
    element = harness.routeNativeElement as HTMLElement;
  }

  async function render(): Promise<void> {
    TestBed.tick();
    http
      .match((request) => request.url === '/api/vacancies')
      .forEach((request) => {
        if (vacanciesDown) flushProblem(request, 503, 'Down');
        else request.flush(vacancies);
      });
    if (!runsPending) {
      http
        .match((request) => request.url === '/api/runs')
        .forEach((request) => request.flush({ items: runs }));
    }
    if (!runsPending) await harness.fixture.whenStable();
    harness.detectChanges();
  }

  const scrollIntoView = Element.prototype.scrollIntoView;

  afterEach(() => {
    vacanciesDown = false;
    runs = [];
    runsPending = false;
    Element.prototype.scrollIntoView = scrollIntoView;
    http.match((request) => request.url === '/api/vacancies' || request.url === '/api/runs');
    http.verify();
  });

  const names = () =>
    [...element.querySelectorAll('app-data-table tbody b')].map((b) => b.textContent);

  it('lists the companies with their marks and counts them by mark', async () => {
    await open('/companies');

    expect(names()).toEqual(['Halden Pay AG', 'Halden Payments', 'Rotsee Mobility']);
    expect(element.querySelectorAll('app-data-table tbody tr')[1].textContent).toContain('Blocked');
    const nav = [...element.querySelectorAll('app-screen-nav button')].map((b) =>
      [b.querySelector('.name')?.textContent, b.querySelector('.n')?.textContent].join(' '),
    );
    expect(nav).toEqual(['All companies 3', 'Targets 1', 'Watch list 0', 'Blocked 1']);
  });

  it('says there are no companies yet', async () => {
    await open('/companies', VACANCIES, (request) => request.flush([]));

    expect(element.querySelector('app-data-table')?.textContent).toContain('No companies.');
  });

  const retry = () => element.querySelector<HTMLButtonElement>('app-load-problem button')!.click();

  it('says why the companies could not be read, without an empty list, and Retry reads them', async () => {
    await open('/companies', VACANCIES, (request) =>
      request.flush(null, { status: 503, statusText: 'Down' }),
    );
    expect(element.querySelector('[role=alert]')?.textContent).toContain('The server failed');
    expect(element.querySelector('app-data-table')).toBeNull();
    expect(element.querySelector('.add')).toBeNull();
    expect(element.querySelector('.pane-empty')).toBeNull();
    expect(element.querySelector('app-screen-nav .n')?.textContent).toBe('');

    retry();
    TestBed.tick();
    http.expectOne('/api/companies').flush(COMPANIES);
    await new Promise((resolve) => setTimeout(resolve));
    await render();

    expect(element.querySelector('app-load-problem')).toBeNull();
    expect(names()).toEqual(['Halden Pay AG', 'Halden Payments', 'Rotsee Mobility']);
  });

  it('says that the vacancies of the company could not be read, and Retry reads only them', async () => {
    vacanciesDown = true;
    await open('/companies?id=c1');
    const section = element.querySelector('section[aria-label="Vacancies of the company"]')!;
    expect(section.querySelector('app-load-problem .text')?.textContent).toBe(
      en.companies.vacanciesFailed,
    );

    vacanciesDown = false;
    retry();
    await render();

    expect(section.querySelector('app-load-problem')).toBeNull();
    expect(section.querySelectorAll('tbody tr').length).toBeGreaterThan(0);
  });

  it('opens the first company listed when the address names none', async () => {
    await open('/companies');

    expect(element.querySelector('h3')?.textContent).toBe('Halden Pay AG');
    expect(element.querySelector('app-data-table tbody tr.is-current')?.textContent).toContain(
      'Halden Pay AG',
    );
  });

  it('lists the vacancies of the company with their status and a link to each', async () => {
    await open('/companies?id=c1');

    const table = element.querySelector('section[aria-label="Vacancies of the company"]')!;
    const rows = [...table.querySelectorAll('tbody tr')].map((tr) =>
      [...tr.querySelectorAll('td')].map((td) => td.textContent?.trim()),
    );
    expect(rows).toEqual([
      ['Tech Lead Payments', 'New', '20 Nov'],
      ['Java Engineer', 'Rejected', '—'],
    ]);
    expect(table.querySelector('tbody a')?.getAttribute('href')).toBe('/vacancy/v1');
    expect(table.querySelector('h4 small')?.textContent).toBe('2');
  });

  it('says how many of more vacancies than one page it shows', async () => {
    await open('/companies?id=c1', { ...VACANCIES, total: 61 });

    expect(
      element.querySelector('section[aria-label="Vacancies of the company"] h4 small')?.textContent,
    ).toBe('2 of 61, newest first');
  });

  it('filters by mark and searches names and aliases', async () => {
    await open('/companies');

    (element.querySelectorAll('app-screen-nav button')[3] as HTMLButtonElement).click();
    await render();
    expect(names()).toEqual(['Halden Payments']);

    (element.querySelectorAll('app-screen-nav button')[0] as HTMLButtonElement).click();
    const search = element.querySelector('input[type=search]') as HTMLInputElement;
    search.value = 'rot';
    search.dispatchEvent(new Event('input'));
    await render();
    expect(names()).toEqual(['Rotsee Mobility']);
  });

  it.each([
    ['web_search_unavailable', 'the key gives no web search'],
    [null, 'No brief yet'],
  ])(
    'says why a company has no brief after a run whose briefs ended with %s',
    async (problem, words) => {
      runs = [{ builtIn: { briefs: 0, tasks: [{ task: 'company_briefs', problem }] } }];
      await open('/companies?id=c2');

      expect(element.querySelector('app-company-card')?.textContent).toContain(words);
    },
  );

  it('draws a company without a brief only once the reason is read', async () => {
    runsPending = true;
    await open('/companies?id=c2');

    expect(element.querySelector('app-company-card')).toBeNull();
    expect(element.querySelector('.pane-empty')).toBeNull();

    runsPending = false;
    await render();

    expect(element.querySelector('app-company-card')?.textContent).toContain('No brief yet');
  });

  it('keeps a company without a brief and the runs it read through a save', async () => {
    await open('/companies?id=c2');
    const form = element.querySelector('form[aria-label="Your marks of the company"]');

    (form?.querySelector('button[type=submit]') as HTMLButtonElement).click();
    const put = await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/companies/c2' }));
    put.flush({ ...COMPANIES[1], version: 2 });
    TestBed.tick();
    http.expectNone((request) => request.url === '/api/runs');
    await render();

    expect(element.querySelector('form[aria-label="Your marks of the company"]')).toBe(form);
  });

  it('shows the selected company with its brief and saves its marks', async () => {
    await open('/companies?id=c1');

    expect(element.querySelector('h3')?.textContent).toBe('Halden Pay AG');
    expect(element.querySelector('app-company-card')?.textContent).toContain('Card acquirer');

    (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
    await render();
    const reason = element.querySelector('.indent input') as HTMLInputElement;
    reason.value = 'Consulting only';
    reason.dispatchEvent(new Event('input'));
    await render();
    (
      element.querySelector(
        'form[aria-label="Your marks of the company"] button[type=submit]',
      ) as HTMLButtonElement
    ).click();

    const put = await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/companies/c1' }));
    expect(put.request.body).toEqual({
      name: 'Halden Pay AG',
      aliases: [],
      blocked: { reason: 'Consulting only' },
      watch: false,
      target: null,
      version: 2,
    });
    put.flush(company({ blocked: { reason: 'Consulting only' }, version: 3 }));
    await render();

    expect(element.querySelector('.notice-ok')?.textContent).toContain('Saved.');
    expect(element.querySelectorAll('app-data-table tbody tr')[0].textContent).toContain('Blocked');
  });

  describe('renaming a company', () => {
    const nameField = () =>
      element.querySelector<HTMLInputElement>(
        'form[aria-label="Your marks of the company"] input.field',
      );
    const hint = () => element.querySelector('#company-rename-hint');
    const typeName = async (name: string) => {
      const input = nameField()!;
      input.value = name;
      input.dispatchEvent(new Event('input'));
      await render();
    };

    beforeEach(async () => {
      await open('/companies?id=c1');
    });

    it('says nothing while the name is as saved', () => {
      expect(hint()).toBeNull();
      expect(nameField()?.hasAttribute('aria-describedby')).toBe(false);
    });

    it('says that the old name stays as an alias, tied to the field, while the name differs', async () => {
      await typeName('Halden Pay Group');

      expect(hint()?.textContent).toBe(
        'The old name stays as an alias, so new postings under it still come to this company.',
      );
      expect(nameField()?.getAttribute('aria-describedby')).toBe('company-rename-hint');
    });

    it('takes the hint back when the name is typed back, or only its case or spaces differ', async () => {
      await typeName('Halden Pay Group');
      await typeName(' halden pay ag ');

      expect(hint()).toBeNull();
    });

    it('says nothing for an empty name, which is refused instead', async () => {
      await typeName('  ');

      expect(hint()).toBeNull();
    });

    it('shows the old name among the aliases once saved, without reading again', async () => {
      await typeName('Halden Pay Group');
      element
        .querySelector<HTMLButtonElement>(
          'form[aria-label="Your marks of the company"] button[type=submit]',
        )!
        .click();
      const put = await vi.waitFor(() =>
        http.expectOne({ method: 'PUT', url: '/api/companies/c1' }),
      );
      put.flush(company({ name: 'Halden Pay Group', aliases: ['Halden Pay AG'], version: 3 }));
      await render();

      expect(nameField()?.value).toBe('Halden Pay Group');
      expect(element.querySelector<HTMLTextAreaElement>('textarea')?.value).toBe('Halden Pay AG');
      expect(hint()).toBeNull();
    });
  });

  describe('when the company changed in between', () => {
    const form = () => element.querySelector('form[aria-label="Your marks of the company"]')!;
    const nameField = () => form().querySelector<HTMLInputElement>('input.field')!;
    const aliases = () => form().querySelector('textarea')!;
    const saveButton = () => form().querySelector<HTMLButtonElement>('button[type=submit]')!;
    const reloadKeeping = () =>
      form().querySelector<HTMLButtonElement>('app-save-conflict button')!.click();
    const message = () => element.querySelector('[aria-live] > .message')?.textContent?.trim();

    function type(field: HTMLInputElement | HTMLTextAreaElement, value: string): void {
      field.value = value;
      field.dispatchEvent(new Event('input'));
    }

    async function refusedSave(): Promise<void> {
      await open('/companies?id=c1');
      type(nameField(), 'Halden Pay Group');
      await render();
      saveButton().click();
      flushProblem(
        await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/companies/c1' })),
        409,
        'Company c1 changed since it was read, or is gone',
      );
      await render();
    }

    async function read(stored: object[]): Promise<void> {
      reloadKeeping();
      await vi.waitFor(() => http.expectOne('/api/companies').flush(stored));
      await new Promise((resolve) => setTimeout(resolve));
      await render();
    }

    const elsewhere = company({ aliases: ['Halden Pay', 'HP'], watch: true, version: 9 });

    it('keeps the typed name and holds Save until the company is read again', async () => {
      await refusedSave();

      expect(form().querySelector('app-save-conflict')?.textContent).toContain(
        'The company changed since you opened it.',
      );
      expect(nameField().value).toBe('Halden Pay Group');
      expect(saveButton().disabled).toBe(true);
      http.expectNone('/api/companies');
    });

    it('puts the typed name on the stored company and saves it with its version', async () => {
      await refusedSave();

      await read([elsewhere, ...COMPANIES.slice(1)]);

      expect(form().querySelector('app-save-conflict')).toBeNull();
      expect(nameField().value).toBe('Halden Pay Group');
      expect(aliases().value).toBe('Halden Pay\nHP');
      expect(message()).toContain('The stored version is loaded with your unsaved changes');

      saveButton().click();
      const save = await vi.waitFor(() =>
        http.expectOne({ method: 'PUT', url: '/api/companies/c1' }),
      );
      expect(save.request.body).toMatchObject({
        name: 'Halden Pay Group',
        aliases: ['Halden Pay', 'HP'],
        watch: true,
        version: 9,
      });
      save.flush(company({ name: 'Halden Pay Group', version: 10 }));
      await render();
    });

    it('keeps the way on when the typed text is undone', async () => {
      await refusedSave();

      type(nameField(), company().name);
      await render();

      expect(form().querySelector('app-save-conflict button')).not.toBeNull();
      await read([elsewhere, ...COMPANIES.slice(1)]);
      expect(aliases().value).toBe('Halden Pay\nHP');
      expect(message()).toBe('The stored version is loaded. It already holds your changes.');
    });

    it('keeps the input and says so when the company is gone', async () => {
      await refusedSave();

      await read(COMPANIES.slice(1));

      expect(form().querySelector('app-save-conflict')?.textContent).toContain('no longer stored');
      expect(nameField().value).toBe('Halden Pay Group');
    });

    it('keeps the input and the reason when the read fails too', async () => {
      await refusedSave();

      reloadKeeping();
      flushProblem(await vi.waitFor(() => http.expectOne('/api/companies')), 503, 'Down');
      await new Promise((resolve) => setTimeout(resolve));
      await render();

      expect(form().querySelector('app-save-conflict')?.textContent).toContain('The server failed');
      expect(nameField().value).toBe('Halden Pay Group');
    });
  });

  it('shows the server why a new name is refused', async () => {
    await open('/companies?id=c1');
    const name = element.querySelector(
      'form[aria-label="Your marks of the company"] input.field',
    ) as HTMLInputElement;
    name.value = 'Halden Payments';
    name.dispatchEvent(new Event('input'));
    await render();

    (
      element.querySelector(
        'form[aria-label="Your marks of the company"] button[type=submit]',
      ) as HTMLButtonElement
    ).click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/companies/c1' })),
      409,
      'Компания с именем «Halden Payments» уже есть',
      { type: NAME_TAKEN },
    );
    await render();

    expect(element.querySelector('.notice-error')?.textContent?.trim()).toBe(
      'Компания с именем «Halden Payments» уже есть',
    );
    http.expectNone('/api/companies');
    expect(name.value).toBe('Halden Payments');
  });

  it('brings the message of a save into sight', async () => {
    const scrolled: Element[] = [];
    const scrollIntoView = vi.fn(function (this: Element) {
      scrolled.push(this);
    });
    Element.prototype.scrollIntoView = scrollIntoView;
    await open('/companies?id=c1');

    (
      element.querySelector(
        'form[aria-label="Your marks of the company"] button[type=submit]',
      ) as HTMLButtonElement
    ).click();
    (await vi.waitFor(() => http.expectOne({ method: 'PUT', url: '/api/companies/c1' }))).flush(
      company({ version: 3 }),
    );
    await render();

    expect(scrolled).toContain(element.querySelector('.notice-ok'));
  });

  async function findToMerge(text: string): Promise<void> {
    const search = element.querySelector('section[aria-label="Merge"] input') as HTMLInputElement;
    search.value = text;
    search.dispatchEvent(new Event('input'));
    await render();
  }

  const mergeOptions = () =>
    [...element.querySelectorAll('section[aria-label="Merge"] .matches label')].map((label) =>
      label.textContent?.replace(/\s+/g, ' ').trim(),
    );

  async function questionOnMerge(): Promise<Question | null> {
    await findToMerge('payments');
    (element.querySelector('input[name=merge-with][value=c2]') as HTMLInputElement).click();
    await render();
    [...element.querySelectorAll<HTMLButtonElement>('section[aria-label="Merge"] button')]
      .find((b) => b.textContent?.trim() === 'Merge Halden Payments into Halden Pay AG')
      ?.click();
    const confirmation = TestBed.inject(Confirmation);
    await vi.waitFor(() => expect(confirmation.question()).not.toBeNull());
    return confirmation.question();
  }

  it('finds the other record by name or alias, never the company itself', async () => {
    await open('/companies?id=c1');

    await findToMerge('halden');

    expect(mergeOptions()).toEqual(['Halden Payments']);
  });

  it('says when no other record matches', async () => {
    await open('/companies?id=c1');

    await findToMerge('zzz');

    expect(element.querySelector('section[aria-label="Merge"] .note')?.textContent).toBe(
      'No other company “zzz”.',
    );
    expect(
      (element.querySelector('section[aria-label="Merge"] button') as HTMLButtonElement).disabled,
    ).toBe(true);
  });

  it('asks with both records named and merges nothing on Cancel', async () => {
    await open('/companies?id=c1');

    expect(await questionOnMerge()).toEqual({
      title: 'Merge Halden Payments into Halden Pay AG?',
      text: 'Halden Payments will be removed: its name becomes an alias, its vacancies and applications move to Halden Pay AG.',
      confirm: 'Merge',
    });
    TestBed.inject(Confirmation).answer(false);
    await render();

    http.expectNone({ method: 'POST', url: '/api/companies/c1/merge' });
  });

  it('merges another record of the same company and reads its vacancies again', async () => {
    await open('/companies?id=c1');
    await questionOnMerge();
    TestBed.inject(Confirmation).answer(true);

    const post = await vi.waitFor(() =>
      http.expectOne({ method: 'POST', url: '/api/companies/c1/merge' }),
    );
    expect(post.request.body).toEqual({ companyId: 'c2' });
    post.flush(company({ aliases: ['Halden Payments'], version: 3 }));
    const reread = await vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne('/api/vacancies?companyId=c1&page=0');
    });
    reread.flush(VACANCIES);
    await render();

    expect(names()).toEqual(['Halden Pay AG', 'Rotsee Mobility']);
    expect(element.querySelector('.notice-ok')?.textContent).toBe(
      'Halden Payments is merged into Halden Pay AG.',
    );
  });

  describe('a repeated press on Merge', () => {
    const MERGE_URL = { method: 'POST', url: '/api/companies/c1/merge' };

    const button = () =>
      element.querySelector<HTMLButtonElement>('section[aria-label="Merge"] > button')!;
    const busy = () => [button().getAttribute('aria-disabled'), button().getAttribute('aria-busy')];
    const confirmation = () => TestBed.inject(Confirmation);

    async function released(): Promise<void> {
      await vi.waitFor(() => {
        harness.detectChanges();
        expect(busy()).toEqual([null, null]);
      });
    }

    async function goAhead(): Promise<TestRequest> {
      confirmation().answer(true);
      return vi.waitFor(() => http.expectOne(MERGE_URL));
    }

    it('asks one question and sends one merge', async () => {
      await open('/companies?id=c1');
      await questionOnMerge();
      confirmation().answer(false);
      await released();
      const ask = vi.spyOn(confirmation(), 'ask');

      button().focus();
      button().click();
      button().click();
      const post = await goAhead();
      button().click();
      TestBed.tick();

      expect(ask).toHaveBeenCalledTimes(1);
      expect(busy()).toEqual(['true', 'true']);
      expect(document.activeElement).toBe(button());
      http.expectNone(MERGE_URL);
      post.flush(company({ aliases: ['Halden Payments'], version: 3 }));
      await vi.waitFor(() => {
        TestBed.tick();
        http.expectOne('/api/vacancies?companyId=c1&page=0').flush(VACANCIES);
      });
    });

    it('is not busy after Cancel', async () => {
      await open('/companies?id=c1');
      await questionOnMerge();

      confirmation().answer(false);
      await released();

      button().click();
      expect(confirmation().question()).not.toBeNull();
      confirmation().answer(false);
    });

    it.each([409, 500, 0])(
      'keeps the chosen record and merges again after an answer of %i',
      async (status) => {
        await open('/companies?id=c1');
        await questionOnMerge();
        const post = await goAhead();

        if (status === 0) post.error(new ProgressEvent('error'));
        else post.flush(null, { status, statusText: 'Refused' });
        await released();

        expect(element.querySelector('.notice-error')).not.toBeNull();
        button().click();
        (await goAhead()).flush(null, { status: 500, statusText: 'Down' });
        await render();
      },
    );
  });

  describe('a repeated press on Save and Add', () => {
    const form = () => element.querySelector('form[aria-label="Your marks of the company"]')!;
    const save = () => form().querySelector<HTMLButtonElement>('button[type=submit]')!;
    const add = () => element.querySelector<HTMLButtonElement>('form.add button')!;
    const nameOfCompany = () => form().querySelector<HTMLInputElement>('input.field')!;
    const nameToAdd = () => element.querySelector<HTMLInputElement>('#new-company')!;

    function type(field: HTMLInputElement, value: string): void {
      field.value = value;
      field.dispatchEvent(new Event('input'));
    }

    it('sends one save, keeps the focus on Save and the name after a 500 and a failure', async () => {
      await open('/companies?id=c1');
      type(nameOfCompany(), 'Halden Pay Group');
      await render();
      save().focus();

      const put = { method: 'PUT', url: '/api/companies/c1' };
      const press = () => save().click();
      const settled = () => vi.waitFor(() => expectIdle(save()));
      press();
      press();
      const first = await vi.waitFor(() => http.expectOne(put));
      TestBed.tick();
      expectBusy(save());
      expect(document.activeElement).toBe(save());
      first.flush(null, { status: 500, statusText: 'Down' });
      await render();
      await settled();
      press();
      const second = await vi.waitFor(() => http.expectOne(put));
      second.error(new ProgressEvent('error'));
      await render();
      await settled();

      expect(nameOfCompany().value).toBe('Halden Pay Group');
    });

    it('sends one add per press, keeps the focus on Add and the name after a refusal', async () => {
      await open('/companies');
      type(nameToAdd(), 'Gurten Software');
      await render();
      add().focus();

      const last = await expectOneRequestPerPress({
        http,
        request: { method: 'POST', url: '/api/companies' },
        press: () => add().click(),
        settle: async () => {
          await render();
          await vi.waitFor(() => expectIdle(add()));
        },
      });
      TestBed.tick();

      expectBusy(add());
      expect(document.activeElement).toBe(add());
      expect(nameToAdd().value).toBe('Gurten Software');
      last.flush(company({ id: 'c4', name: 'Gurten Software', shortBrief: null }));
      await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/companies?id=c4'));
    });
  });

  it('adds a company by hand and selects it', async () => {
    await open('/companies');

    const input = element.querySelector('#new-company') as HTMLInputElement;
    input.value = 'Gurten Software';
    input.dispatchEvent(new Event('input'));
    await render();
    (element.querySelector('form.add button') as HTMLButtonElement).click();

    const post = await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/companies' }));
    expect(post.request.body).toEqual({
      name: 'Gurten Software',
      aliases: [],
      blocked: null,
      watch: false,
      target: null,
    });
    post.flush(company({ id: 'c4', name: 'Gurten Software', shortBrief: null }));

    await vi.waitFor(() => expect(TestBed.inject(Router).url).toBe('/companies?id=c4'));
  });

  async function refuseAdd(): Promise<HTMLInputElement> {
    const input = element.querySelector('#new-company') as HTMLInputElement;
    typeName(input, 'Halden Payments');
    await render();
    (element.querySelector('form.add button') as HTMLButtonElement).click();
    flushProblem(
      await vi.waitFor(() => http.expectOne({ method: 'POST', url: '/api/companies' })),
      409,
      'A company named like Halden Payments is already stored',
      { type: NAME_TAKEN },
    );
    await render();
    return input;
  }

  function typeName(input: HTMLInputElement, name: string): void {
    input.value = name;
    input.dispatchEvent(new Event('input'));
  }

  it('shows a refusal of Add by its field, not in the pane of the selected company', async () => {
    await open('/companies?id=c1');

    const input = await refuseAdd();

    expect(element.querySelector('form.add .notice-error')?.textContent?.trim()).toBe(
      'A company named like Halden Payments is already stored',
    );
    expect(input.getAttribute('aria-describedby')).toBe('new-company-error');
    expect(element.querySelector('[pane] .notice-error')).toBeNull();
  });

  it('drops the refusal of Add once its name is edited', async () => {
    await open('/companies?id=c1');
    const input = await refuseAdd();

    typeName(input, 'Halden Payments Ost');
    await render();

    expect(element.querySelector('form.add .notice-error')).toBeNull();
    expect(input.getAttribute('aria-describedby')).toBeNull();
  });

  it('drops the refusal of Add once another company is picked', async () => {
    await open('/companies?id=c1');
    const input = await refuseAdd();

    await harness.navigateByUrl('/companies?id=c2');
    await render();

    expect(element.querySelector('form.add .notice-error')).toBeNull();
    expect(input.getAttribute('aria-describedby')).toBeNull();
  });

  describe('leaving the page', () => {
    const page = () => harness.routeDebugElement!.componentInstance as CompaniesPage;

    async function block(reason: string): Promise<void> {
      (element.querySelector('input[type=checkbox]') as HTMLInputElement).click();
      await render();
      const input = element.querySelector('.indent input') as HTMLInputElement;
      input.value = reason;
      input.dispatchEvent(new Event('input'));
      await render();
    }

    it('goes without a question when the form is as saved', async () => {
      await open('/companies?id=c1');

      expect(questionOnLeaving(page())).toBeNull();
    });

    it('asks to discard the changed fields of the company', async () => {
      await open('/companies?id=c1');
      await block('Consulting only');

      expect(questionOnLeaving(page())).toBe('Discard 2 unsaved changes?');
    });

    it('keeps the first company and its draft while the list is searched', async () => {
      await open('/companies');
      await block('Consulting only');

      const search = element.querySelector('app-toolbar input[type=search]') as HTMLInputElement;
      search.value = 'rot';
      search.dispatchEvent(new Event('input'));
      await render();

      expect(element.querySelector('h3')?.textContent).toBe('Halden Pay AG');
      expect(questionOnLeaving(page())).toBe('Discard 2 unsaved changes?');
    });

    it('goes without a question after the save', async () => {
      await open('/companies?id=c1');
      await block('Consulting only');
      (
        element.querySelector(
          'form[aria-label="Your marks of the company"] button[type=submit]',
        ) as HTMLButtonElement
      ).click();
      const put = await vi.waitFor(() =>
        http.expectOne({ method: 'PUT', url: '/api/companies/c1' }),
      );
      put.flush(company({ blocked: { reason: 'Consulting only' }, version: 3 }));
      await render();

      expect(questionOnLeaving(page())).toBeNull();
    });
  });

  it('shows the logo of a company that has one, in the list and in its head', async () => {
    await open('/companies?id=c3');

    const avatars = [...element.querySelectorAll('[list] app-company-avatar .avatar')].map(
      (avatar) => avatar.querySelector('img')?.getAttribute('src') ?? avatar.textContent,
    );
    expect(avatars).toEqual(['HP', 'HP', '/api/companies/c3/logo']);
    expect(element.querySelector('[pane] .pane-head img')?.getAttribute('src')).toBe(
      '/api/companies/c3/logo',
    );
  });

  it('names the interview style in the language of the interface', async () => {
    await open('/companies?id=c1');

    await TestBed.inject(I18n).use('ru');
    harness.detectChanges();

    expect(element.querySelector('[pane] .pane-head p')?.textContent).toContain(
      'Собеседования: практические',
    );
  });
});

describe('companyMarks', () => {
  it('names the marks in the language of the catalog', () => {
    expect(
      companyMarks(ru.companies.pills, company({ blocked: { reason: 'x' }, watch: true })),
    ).toEqual([
      { text: 'Заблокирована', tone: 'red' },
      { text: 'Наблюдение', tone: 'neutral' },
    ]);
  });
});
