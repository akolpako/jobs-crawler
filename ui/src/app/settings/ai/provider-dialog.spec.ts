import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AiTask, ProviderOption } from '../../api/model';
import { flushProblem } from '../../api/problem-testing';
import { expectBusy } from '../../api/write-testing';
import { ANTHROPIC, NO_PROVIDER_KEY, textOf } from './plan-testing';
import { ProviderDialog } from './provider-dialog';

const URL = '/api/model/providers/anthropic';
const KEY = 'sk-ant-test-invented-0000-Xq7d';

describe('ProviderDialog', () => {
  let fixture: ComponentFixture<ProviderDialog>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let said: { stored: ProviderOption[]; checked: (ProviderOption | null)[]; deleted: number };
  let closed: number;

  function open(provider: ProviderOption, users: readonly AiTask[] = []): void {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ProviderDialog);
    element = fixture.nativeElement;
    document.body.append(element);
    fixture.componentRef.setInput('provider', provider);
    fixture.componentRef.setInput('users', users);
    said = { stored: [], checked: [], deleted: 0 };
    closed = 0;
    const dialog = fixture.componentInstance;
    dialog.stored.subscribe((each) => said.stored.push(each));
    dialog.checked.subscribe((each) => said.checked.push(each));
    dialog.deleted.subscribe(() => said.deleted++);
    dialog.closed.subscribe(() => closed++);
    fixture.detectChanges();
  }

  const labels = () => [...element.querySelectorAll('button')].map(textOf);
  const button = (label: string) =>
    [...element.querySelectorAll('button')].find((each) => textOf(each) === label)!;
  const field = () => element.querySelector('input')!;
  const result = () => textOf(element.querySelector('#provider-result'));

  async function press(label: string): Promise<void> {
    button(label).click();
    await settle();
  }

  async function settle(): Promise<void> {
    await new Promise((done) => setTimeout(done));
    TestBed.tick();
  }

  async function save(key: string): Promise<void> {
    field().value = key;
    field().dispatchEvent(new Event('input'));
    TestBed.tick();
    await press('Save key');
  }

  afterEach(() => {
    element.remove();
    http.verify();
  });

  it('asks a new user for a key and where to get one', () => {
    open(NO_PROVIDER_KEY);

    expect(textOf(element.querySelector('h2'))).toBe('Set up Anthropic');
    expect(field().type).toBe('password');
    expect(field().autocomplete).toBe('off');
    expect(element.querySelector('a')!.getAttribute('href')).toBe(
      'https://console.anthropic.com/settings/keys',
    );
    expect(labels()).toEqual(['Cancel', 'Save key']);
  });

  it.each(['missing', 'accepted'] as const)(
    'warns about the free tier of Google with a key %s',
    (state) => {
      open({ ...NO_PROVIDER_KEY, provider: 'gemini', name: 'Google Gemini', state });

      expect(textOf(element.querySelector('#provider-hint'))).toContain(
        'On the free tier Google uses what you send to improve its products.',
      );
    },
  );

  it('does not warn about the free tier for another provider', () => {
    open(ANTHROPIC);

    expect(textOf(element.querySelector('#provider-hint'))).not.toContain('free tier');
  });

  it('sends the key without the spaces around it and gives the provider to the page', async () => {
    open(NO_PROVIDER_KEY);

    await save(` ${KEY} `);
    expectBusy(button('Save key'), button('Cancel'));
    const request = http.expectOne({ url: URL, method: 'PUT' });
    request.flush(ANTHROPIC);
    await settle();

    expect(request.request.body).toEqual({ key: KEY });
    expect(said.stored).toEqual([ANTHROPIC]);
  });

  it('saves once however often it is pressed and keeps the focus', async () => {
    open(NO_PROVIDER_KEY);
    field().value = KEY;
    field().dispatchEvent(new Event('input'));
    button('Save key').focus();

    await press('Save key');
    await press('Save key');

    expectBusy(button('Save key'));
    expect(document.activeElement).toBe(button('Save key'));
    http.expectOne({ url: URL, method: 'PUT' }).flush(ANTHROPIC);
  });

  it('checks once however often it is pressed and keeps the focus', async () => {
    open(ANTHROPIC);
    button('Check key').focus();

    await press('Check key');
    await press('Check key');

    expectBusy(button('Check key'), button('Delete key'), button('Save key'));
    expect(document.activeElement).toBe(button('Check key'));
    http.expectOne(`${URL}/check`).flush(ANTHROPIC);
  });

  it('goes to the empty field instead of saving nothing', async () => {
    open(NO_PROVIDER_KEY);

    await press('Save key');

    expect(document.activeElement).toBe(field());
  });

  it('keeps a refused key in the field and says that nothing is saved', async () => {
    open(NO_PROVIDER_KEY);

    await save(KEY);
    flushProblem(http.expectOne(URL), 400, 'Anthropic rejected the key');
    await settle();

    expect(result()).toBe('Anthropic rejected the key. Nothing is saved.');
    expect(field().value).toBe(KEY);
    expect(document.activeElement).toBe(field());
    expect(said.stored).toEqual([]);
  });

  it.each<[Partial<ProviderOption>, string, string[]]>([
    [{}, '', ['Delete key', 'Check key', 'Cancel', 'Save key']],
    [
      { state: 'rejected' },
      'Anthropic rejected the key.',
      ['Delete key', 'Check key', 'Cancel', 'Save key'],
    ],
    [
      { state: 'unchecked' },
      'The key is saved but not checked: Anthropic did not answer.',
      ['Delete key', 'Check key', 'Cancel', 'Save key'],
    ],
    [
      { state: 'unreadable' },
      'The key …Xq7d cannot be read: the server has another master key now',
      ['Delete key', 'Cancel', 'Save key'],
    ],
  ])('says what is wrong with the stored key: %o', (change, words, buttons) => {
    open({ ...ANTHROPIC, ...change });

    expect(textOf(element.querySelector('h2'))).toBe('Anthropic');
    expect(result()).toBe(words);
    expect(labels()).toEqual(buttons);
  });

  it('checks the stored key again', async () => {
    open(ANTHROPIC);

    await press('Check key');
    http.expectOne({ url: `${URL}/check`, method: 'POST' }).flush(ANTHROPIC);
    await settle();

    expect(result()).toBe('Accepted, checked now.');
    expect(said.checked).toEqual([ANTHROPIC]);
  });

  it('says why a check failed and has the page read the provider again', async () => {
    open(ANTHROPIC);

    await press('Check key');
    flushProblem(http.expectOne(`${URL}/check`), 503, 'Boom');
    await settle();

    expect(result()).toBe('Anthropic did not answer.');
    expect(said.checked).toEqual([null]);
  });

  it('deletes a key no task uses at once', async () => {
    open(ANTHROPIC);

    await press('Delete key');
    http.expectOne({ url: URL, method: 'DELETE' }).flush(null);
    await settle();

    expect(said.deleted).toBe(1);
  });

  it('names the tasks that lose their model before it deletes the key', async () => {
    open(ANTHROPIC, ['rating', 'translation']);

    await press('Delete key');
    expect(result()).toBe('Will have no model: Rating, Translation.');
    await press('Delete anyway');
    http.expectOne({ url: `${URL}?release=true`, method: 'DELETE' }).flush(null);
    await settle();

    expect(said.deleted).toBe(1);
  });

  it('names the tasks another tab has given to the provider meanwhile', async () => {
    open(ANTHROPIC);

    await press('Delete key');
    http
      .expectOne(URL)
      .flush(
        { status: 409, detail: 'In use', tasks: ['rating'] },
        { status: 409, statusText: 'Conflict' },
      );
    await settle();

    expect(result()).toBe('Will have no model: Rating.');
    expect(labels()).toContain('Delete anyway');
    expect(said.deleted).toBe(0);
  });

  it('closes on Cancel and Esc, but not while a request runs', async () => {
    open(ANTHROPIC);
    const escape = () =>
      field().dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));

    await press('Cancel');
    escape();
    expect(closed).toBe(2);

    await press('Check key');
    escape();
    expect(closed).toBe(2);
    http.expectOne(`${URL}/check`).flush(ANTHROPIC);
  });
});
