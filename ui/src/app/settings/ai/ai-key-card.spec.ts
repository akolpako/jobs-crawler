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

  it.each([
    [400, 'rejected', 'Replace it with a key that Anthropic accepts.', 'bad'],
    [
      503,
      'unreachable',
      'The key is saved but not checked: Anthropic could not be reached. “Check key” checks it.',
      'warn',
    ],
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
    const REFUSED = 'Anthropic did not accept the key: check it or create a new one';

    function field(): HTMLInputElement {
      return element.querySelector<HTMLInputElement>('input[type=password]')!;
    }

    async function openInPage(key: ModelKey): Promise<void> {
      await open(key);
      document.body.appendChild(element);
    }

    async function replaceWithTyped(): Promise<void> {
      button('Replace').click();
      await fixture.whenStable();
      await typeKey();
    }

    async function refuse(): Promise<void> {
      flushProblem(http.expectOne(PUT), 400, REFUSED);
      await vi.waitFor(() => expect(text('#ai-key-error')).toBe(REFUSED));
    }

    afterEach(() => element.remove());

    it('asks for no second check and gives the focus to Check key', async () => {
      await openInPage(NO_KEY);
      await typeKey();
      field().focus();

      const put = http.expectOne(PUT);
      expect(put.request.body).toEqual({ key: TYPED });
      put.flush(ACCEPTED_KEY);
      await vi.waitFor(() => expect(document.activeElement).toBe(button('Check key')));

      expect(text('.key-line')).toContain('Set · …Xq7d · saved 5 Dec 2026');
      expect(text('.result')).toMatch(/^Accepted · models: 3 · checked 5 Dec 2026, \d\d:20$/);
      expect(emitted).toEqual([ACCEPTED_KEY]);
    });

    it('says that the key is being checked, is sent once and keeps the focus', async () => {
      await openInPage(NO_KEY);
      field().value = TYPED;
      field().dispatchEvent(new Event('input'));
      await fixture.whenStable();
      button('Save key').focus();

      button('Save key').click();
      element.querySelector('form')!.dispatchEvent(new Event('submit'));
      const put = http.expectOne(PUT);
      fixture.detectChanges();

      expectBusy(button('Save key'));
      expect(document.activeElement).toBe(button('Save key'));
      expect(field().readOnly).toBe(true);
      expect(field().disabled).toBe(false);
      expect(text('.key-answer[aria-live=polite]')).toBe('Checking…');
      put.flush(ACCEPTED_KEY);
      await checkAnswered();
    });

    it('says a refusal at the field and keeps what was typed, without a key', async () => {
      await openInPage(NO_KEY);
      await typeKey();

      await refuse();

      expect(element.querySelector('.key-answer[aria-live=polite] #ai-key-error')).not.toBeNull();
      expect(field().getAttribute('aria-invalid')).toBe('true');
      expect(field().getAttribute('aria-describedby')).toBe('ai-key-error ai-key-hint');
      expect(field().value).toBe(TYPED);
      expect(field().readOnly).toBe(false);
      expect(element.querySelector('.key-line')).toBeNull();
      expect(emitted).toEqual([]);
    });

    it('takes the refusal back once the key typed changes', async () => {
      await openInPage(NO_KEY);
      await typeKey();
      await refuse();

      field().value = `${TYPED}9`;
      field().dispatchEvent(new Event('input'));
      await fixture.whenStable();

      expect(element.querySelector('#ai-key-error')).toBeNull();
      expect(field().getAttribute('aria-invalid')).toBeNull();
      expect(field().getAttribute('aria-describedby')).toBe('ai-key-hint');
    });

    it('returns to the earlier key with Cancel after its replacement is refused', async () => {
      await openInPage(ACCEPTED_KEY);
      await replaceWithTyped();
      await refuse();

      button('Cancel').click();
      await vi.waitFor(() => expect(document.activeElement).toBe(button('Replace')));

      expect(text('.key-line')).toContain('Set · …Xq7d');
      expect(text('.result')).toMatch(/^Accepted/);
      expect(emitted).toEqual([]);
      button('Replace').click();
      await vi.waitFor(() => expect(document.activeElement).toBe(field()));
      expect(field().value).toBe('');
      expect(element.querySelector('#ai-key-error')).toBeNull();
    });

    it('says a failure of the server apart from the field', async () => {
      await openInPage(NO_KEY);
      await typeKey();

      flushProblem(http.expectOne(PUT), 503, 'Boom.');
      await vi.waitFor(() => expect(element.querySelector('.notice-error')).not.toBeNull());

      expect(element.querySelector('#ai-key-error')).toBeNull();
      expect(field().getAttribute('aria-invalid')).toBeNull();
      expect(field().value).toBe(TYPED);
    });

    it('says that a key the provider could not be asked about is saved but not checked', async () => {
      await openInPage(NO_KEY);
      await typeKey();
      field().focus();

      http.expectOne(PUT).flush({ ...ACCEPTED_KEY, checkOutcome: 'unreachable' });
      await vi.waitFor(() => expect(document.activeElement).toBe(button('Check key')));

      expect(text('.result')).toBe(
        'The key is saved but not checked: Anthropic could not be reached. “Check key” checks it.',
      );
      expect(element.querySelector('.result')!.classList).toContain('warn');
      expect(button('Check key').getAttribute('aria-describedby')).toBe('ai-key-result');
    });
  });

  it('does not call a key the provider refused set, and keeps it', async () => {
    await open({ ...ACCEPTED_KEY, checkOutcome: 'rejected' });

    expect(text('.key-line .refused')).toBe('Not accepted');
    expect(text('.key-line')).toContain('Not accepted · …Xq7d · saved 5 Dec 2026');
    expect(element.querySelector('.key-line .set')).toBeNull();
    expect(text('.result')).toBe('Replace it with a key that Anthropic accepts.');
  });

  it('calls a key that was never checked set, and claims no check', async () => {
    await open(KEY);

    expect(text('.key-line .set')).toBe('Set');
    expect(text('.result')).toBe('');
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
