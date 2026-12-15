import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ModelKey } from '../../api/model';
import { flushProblem } from '../../api/problem-testing';
import { expectBusy, expectIdle, expectOneRequestPerPress } from '../../api/write-testing';
import { AiKeyCard } from './ai-key-card';
import { ACCEPTED_KEY, KEY, NO_KEY } from './ai-testing';

const TYPED = 'sk-ant-api03-invented-key-Ab12';

describe('AiKeyCard', () => {
  let fixture: ComponentFixture<AiKeyCard>;
  let http: HttpTestingController;
  let element: HTMLElement;
  let emitted: ModelKey[];

  async function open(key: ModelKey): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AiKeyCard);
    fixture.componentRef.setInput('key', key);
    fixture.componentRef.setInput('models', 3);
    emitted = [];
    fixture.componentInstance.changed.subscribe((changed) => {
      emitted.push(changed);
      fixture.componentRef.setInput('key', changed);
    });
    element = fixture.nativeElement;
    await fixture.whenStable();
  }

  function text(selector: string): string {
    return (element.querySelector(selector)?.textContent ?? '').replace(/\s+/g, ' ').trim();
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (candidate) => candidate.textContent?.trim() === label,
    )!;
  }

  async function typeKey(): Promise<void> {
    const field = element.querySelector<HTMLInputElement>('input[type=password]')!;
    field.value = TYPED;
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  async function checkAnswered(): Promise<void> {
    await vi.waitFor(() => expectIdle(button('Check key')));
  }

  afterEach(() => http.verify());

  it('offers a password field without a key', async () => {
    await open(NO_KEY);

    const field = element.querySelector<HTMLInputElement>('input[type=password]')!;
    expect(field.autocomplete).toBe('off');
    expect(button('Save key').disabled).toBe(true);
    expect(button('Cancel')).toBeUndefined();
  });

  it('saves the key and checks it at once', async () => {
    await open(NO_KEY);

    await typeKey();
    const put = http.expectOne({ method: 'PUT', url: '/api/model/key' });
    expect(put.request.body).toEqual({ key: TYPED });
    put.flush(KEY);
    const check = await vi.waitFor(() =>
      http.expectOne({ method: 'POST', url: '/api/model/key/check' }),
    );
    await fixture.whenStable();
    expect(text('.result')).toBe('Checking…');
    check.flush(ACCEPTED_KEY);
    await checkAnswered();

    expect(text('.key-line')).toContain('Set · …Xq7d · saved 5 Dec 2026');
    expect(text('.result')).toMatch(/^Accepted · models: 3 · checked 5 Dec 2026, \d\d:20$/);
    expect(emitted).toEqual([KEY, ACCEPTED_KEY]);
  });

  it('says the server refused a key of the wrong form', async () => {
    await open(NO_KEY);

    await typeKey();
    flushProblem(
      http.expectOne({ method: 'PUT', url: '/api/model/key' }),
      400,
      'This is not an API key.',
    );
    await vi.waitFor(() => expect(text('.notice-error')).toBe('This is not an API key.'));
  });

  it.each([
    [400, 'rejected', 'Anthropic did not accept the key. Replace it.', 'bad'],
    [503, 'unreachable', 'Anthropic could not be reached. Try again later.', 'warn'],
  ] as const)(
    'reads the stored outcome after a check answered %i',
    async (status, outcome, said, kind) => {
      await open(KEY);

      button('Check key').click();
      flushProblem(http.expectOne({ method: 'POST', url: '/api/model/key/check' }), status, 'No.');
      const reread = await vi.waitFor(() =>
        http.expectOne({ method: 'GET', url: '/api/model/key' }),
      );
      reread.flush({ ...KEY, checkOutcome: outcome, checkedAt: '2026-12-05T13:20:00Z' });
      await checkAnswered();

      expect(text('.result')).toBe(said);
      expect(element.querySelector('.result')!.classList).toContain(kind);
    },
  );

  describe('a press on Check key', () => {
    afterEach(() => element.remove());

    it('sends one check, keeps the focus and checks again after a refusal', async () => {
      await open(ACCEPTED_KEY);
      document.body.appendChild(element);
      button('Check key').focus();

      const last = await expectOneRequestPerPress({
        http,
        request: { method: 'POST', url: '/api/model/key/check' },
        press: () => button('Check key').click(),
        settle: () =>
          vi.waitFor(() => {
            fixture.detectChanges();
            expectIdle(button('Check key'));
          }),
      });
      fixture.detectChanges();

      expectBusy(button('Check key'), button('Replace'), button('Delete'));
      expect(document.activeElement).toBe(button('Check key'));
      last.flush(ACCEPTED_KEY);
      await checkAnswered();
    });
  });

  describe('Save key', () => {
    const PUT = { method: 'PUT', url: '/api/model/key' };

    afterEach(() => element.remove());

    it('sends one request for a press and Enter in the field, and keeps the key typed after a refusal', async () => {
      await open(NO_KEY);
      document.body.appendChild(element);
      const field = element.querySelector<HTMLInputElement>('input[type=password]')!;
      field.value = TYPED;
      field.dispatchEvent(new Event('input'));
      await fixture.whenStable();
      button('Save key').focus();

      button('Save key').click();
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const put = http.expectOne(PUT);
      fixture.detectChanges();

      expectBusy(button('Save key'));
      expect(document.activeElement).toBe(button('Save key'));
      expect(field.disabled).toBe(true);
      flushProblem(put, 400, 'This is not an API key.');
      await vi.waitFor(() => expectIdle(button('Save key')));
      expect(element.querySelector<HTMLInputElement>('input[type=password]')!.value).toBe(TYPED);
    });
  });

  it('keeps the key in use while a new one is typed, until Cancel', async () => {
    await open(ACCEPTED_KEY);

    button('Replace').click();
    await fixture.whenStable();
    expect(text('label')).toBe('New API key');
    expect(text('.note + .note')).toBe('The key in use stays until the new one is saved.');
    button('Cancel').click();
    await fixture.whenStable();

    expect(text('.key-line')).toContain('…Xq7d');
  });

  it('asks before it deletes the key', async () => {
    await open(ACCEPTED_KEY);

    button('Delete').click();
    await fixture.whenStable();
    expect(text('app-confirm h2')).toBe('Delete the API key?');
    element.querySelectorAll<HTMLButtonElement>('app-confirm button')[1].click();
    await fixture.whenStable();
    http.expectOne({ method: 'DELETE', url: '/api/model/key' }).flush(NO_KEY);
    await vi.waitFor(() => expect(text('.notice-ok')).toBe('The key is deleted.'));

    expect(element.querySelector('input[type=password]')).not.toBeNull();
  });

  it('keeps the key when the question is cancelled', async () => {
    await open(ACCEPTED_KEY);

    button('Delete').click();
    await fixture.whenStable();
    element.querySelectorAll<HTMLButtonElement>('app-confirm button')[0].click();
    await fixture.whenStable();

    expect(element.querySelector('app-confirm')).toBeNull();
    expect(text('.key-line')).toContain('…Xq7d');
  });
});
