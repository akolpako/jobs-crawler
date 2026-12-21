import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ModelChoices, ModelKey, ModelSettings, ModelUsage } from '../../api/model';
import { flushProblem } from '../../api/problem-testing';
import { AiPage } from './ai-page';
import {
  ACCEPTED_KEY,
  checked,
  EXPECTED,
  HAIKU,
  KEY,
  NEW_SONNET,
  NO_KEY,
  OPUS,
  SETTINGS,
  SONNET,
  SONNET_OLD,
  tier,
  UNKNOWN_SONNET,
  USAGE,
} from './ai-testing';
import { PIPELINE } from '../../pipeline/test-data';
import {
  expectFocusInSaveBar,
  expectSaveBarIdle,
  pressSaveTwice,
} from '../../shared/save-bar/save-bar-testing';

const CHECKED = checked([HAIKU, SONNET, SONNET_OLD, OPUS]);

describe('AiPage', () => {
  let fixture: ComponentFixture<AiPage>;
  let http: HttpTestingController;
  let element: HTMLElement;

  async function open(
    choices: ModelChoices = CHECKED,
    key: ModelKey = ACCEPTED_KEY,
    settings: ModelSettings = SETTINGS,
    usage: ModelUsage = USAGE,
  ): Promise<void> {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AiPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/model/settings').flush(settings);
    http.expectOne('/api/model/key').flush(key);
    http.expectOne('/api/model/choices').flush(choices);
    http.expectOne('/api/model/usage').flush(usage);
    await fixture.whenStable();
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (candidate) => candidate.textContent?.trim() === label,
    )!;
  }

  function pipelineReads() {
    return http.match('/api/pipeline');
  }

  function foot(): string {
    return text(element.querySelector('.foot .what'));
  }

  function text(node: Element | null): string {
    if (!node) return '';
    const walker = document.createTreeWalker(node, NodeFilter.SHOW_TEXT);
    const parts: string[] = [];
    for (let current = walker.nextNode(); current; current = walker.nextNode()) {
      parts.push(current.textContent ?? '');
    }
    return parts.join(' ').replace(/\s+/g, ' ').trim();
  }

  function tierRows(): string[] {
    return [...element.querySelectorAll('.tier')].map(text);
  }

  function tierTips(): (string | null)[] {
    return [...element.querySelectorAll('.tier')].map((row) =>
      row.getAttribute('aria-description'),
    );
  }

  function saveButton(): HTMLButtonElement {
    return element.querySelector<HTMLButtonElement>('.savebar button.primary')!;
  }

  function notes(): string[] {
    return [...element.querySelectorAll('.note.quiet:not(.later)')].map(text);
  }

  /** The line about later runs as the user sees it; empty while it is hidden. */
  function laterRuns(): string {
    return text(element.querySelector('.later:not(.off)'));
  }

  function costField(): HTMLInputElement {
    return element.querySelectorAll<HTMLInputElement>('.limits input')[1];
  }

  function limited(costUsd: number): ModelSettings {
    return { ...SETTINGS, limits: { ...SETTINGS.limits, costUsd } };
  }

  function radio(value: string): HTMLInputElement {
    return element.querySelector<HTMLInputElement>(`input[name=ai-tier][value=${value}]`)!;
  }

  async function pick(value: string): Promise<void> {
    radio(value).checked = true;
    radio(value).dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  function checkbox(label: string): HTMLInputElement {
    return [...element.querySelectorAll<HTMLInputElement>('.switch input')].find((input) =>
      text(input.parentElement).startsWith(label),
    )!;
  }

  async function toggle(label: string): Promise<void> {
    checkbox(label).click();
    await fixture.whenStable();
  }

  async function type(label: string, value: string): Promise<void> {
    const field = [...element.querySelectorAll<HTMLInputElement>('.limits input')].find((input) =>
      text(input.parentElement).startsWith(label),
    )!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function save(): Promise<void> {
    element.querySelector('form[aria-label=Models]')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  afterEach(() => http.verify());

  describe('without a key', () => {
    it('shows the first models of each tier as expected with their estimates', async () => {
      await open(EXPECTED, NO_KEY);

      expect(tierRows()).toEqual([
        'Economy Haiku 5.5 ≈ $0.71 per 100, first run',
        'Balanced default Haiku 5.5 · Sonnet 5.5 ≈ $1.70 per 100, first run',
        'Better Sonnet 5.5 · Opus 5.5 ≈ $3.84 per 100, first run',
        'Manual',
      ]);
      expect(notes()).toEqual(['Expected models: the server picks them once a key is saved.']);
      expect(radio('balanced').checked).toBe(true);
    });

    it('names what a tier does and the expected ids of its steps in its bubble', async () => {
      await open(EXPECTED, NO_KEY);

      expect(tierTips()[2]).toBe(
        `Stronger on every step, Prepare included. About twice the price. Filter ${SONNET} · Rating ${OPUS} · Prepare ${OPUS} · expected`,
      );
      expect(tierTips()[3]).toBe(
        'Choose the two models yourself; the strong one also does Prepare.',
      );
    });
  });

  it('asks for a check while the key is set but not checked', async () => {
    await open(EXPECTED, KEY);

    expect(notes()).toEqual(['Models not confirmed yet.']);
    expect(tierTips()[1]).toContain('· expected');
  });

  it('shows the models of the check without “expected”', async () => {
    await open();

    expect(tierRows()[1]).toBe(
      'Balanced default Haiku 5.5 · Sonnet 5.5 ≈ $1.70 per 100, first run',
    );
    expect(tierTips()[1]).not.toContain('expected');
    expect(notes()).toEqual([]);
  });

  it('names the model a tier stands in for and that the stand-in costs more', async () => {
    await open(
      checked(
        [HAIKU, SONNET_OLD, OPUS],
        [
          tier('economy', HAIKU, HAIKU),
          tier('balanced', HAIKU, SONNET_OLD, { large: SONNET }),
          tier('quality', SONNET_OLD, OPUS, { small: SONNET }),
        ],
      ),
    );

    expect(tierRows()[1]).toContain(
      'Haiku 5.5 · Sonnet 5 instead of Sonnet 5.5: not available to this key · Sonnet 5 costs more',
    );
    expect(tierRows()[2]).toContain('Sonnet 5 · Opus 5.5 instead of Sonnet 5.5');
  });

  it('names the model Prepare stands in for once, as the rating of its tier does', async () => {
    await open(
      checked(
        [HAIKU, SONNET],
        [
          tier('economy', HAIKU, HAIKU),
          tier('balanced', HAIKU, SONNET),
          tier('quality', SONNET, SONNET, { large: OPUS }),
        ],
      ),
    );

    expect(tierRows()[1]).toContain(
      'Haiku 5.5 · Sonnet 5.5 instead of Opus 5.5: not available to this key ≈',
    );
    expect(element.querySelectorAll('.tier')[2].querySelectorAll('.instead').length).toBe(1);
  });

  it('says when the tier above has no model for Prepare', async () => {
    await open(
      checked(
        [HAIKU],
        [tier('economy', HAIKU, HAIKU), tier('balanced', null, null), tier('quality', null, null)],
      ),
    );

    expect(tierTips()[0]).toContain('Prepare no model available');
  });

  it('says which models of the provider the server does not know and marks them in Manual', async () => {
    await open(checked([HAIKU, SONNET, OPUS, NEW_SONNET], undefined, [UNKNOWN_SONNET]));

    expect(notes()).toEqual([
      'Anthropic offers models the server does not know yet: Claude Sonnet 5.7. The automatic choice takes them after an update of the server; under Manual they can be chosen now, but only with no limit on money.',
    ]);
    await pick('manual');
    const options = [...element.querySelectorAll('#ai-large option')].map(text);
    expect(options).toEqual([HAIKU, SONNET, OPUS, `${NEW_SONNET} · price unknown`]);
  });

  it('leaves the tiers inactive when no model of the table is available', async () => {
    await open(
      checked(
        [NEW_SONNET],
        [tier('economy', null, null), tier('balanced', null, null), tier('quality', null, null)],
        [UNKNOWN_SONNET],
      ),
    );

    expect(
      tierRows()
        .slice(0, 3)
        .every((row) => row.endsWith('no model available')),
    ).toBe(true);
    expect(['economy', 'balanced', 'quality'].map((one) => radio(one).disabled)).toEqual([
      true,
      true,
      true,
    ]);
    expect(radio('manual').disabled).toBe(false);
    expect(notes()[0]).toBe(
      'None of the models the server knows is available to this key. Choose the models under Manual or update the server.',
    );
  });

  describe('estimates', () => {
    it('follow the switches of briefs and translation before Save', async () => {
      await open();

      await toggle('Company briefs');
      expect(tierRows()[1]).toContain('≈ $0.30');
      await toggle('Translate texts');
      expect(tierRows()[1]).toContain('≈ $0.26');
      expect(tierRows()[2]).toContain('≈ $0.88');
    });

    it('say what later runs of the chosen models cost', async () => {
      await open();

      expect(laterRuns()).toBe('Later runs ≈ $1.00 per 100: briefs are kept 3 months');
      await pick('quality');
      expect(laterRuns()).toBe('Later runs ≈ $2.74 per 100: briefs are kept 3 months');
      await pick('manual');
      expect(laterRuns()).toBe('Later runs ≈ $2.74 per 100: briefs are kept 3 months');
    });

    it('say nothing of later runs while briefs are off', async () => {
      await open();

      await toggle('Company briefs');
      expect(laterRuns()).toBe('');

      await toggle('Company briefs');
      expect(laterRuns()).toContain('≈ $1.00');
    });

    it('compare the money limit with a first run, not with a later one', async () => {
      await open(CHECKED, ACCEPTED_KEY, limited(3));

      await pick('quality');

      expect(notes()).toEqual([
        'With this choice a run stops at its limit of $3.00 before all 100 vacancies are evaluated.',
      ]);
    });

    it('say a run stops at its limit when the choice is dearer', async () => {
      await open();

      await pick('quality');

      expect(notes()).toEqual([
        'With this choice a run stops at its limit of $2.00 before all 100 vacancies are evaluated.',
      ]);
    });

    it('compare the money limit with the estimate for the vacancy limit of a step', async () => {
      await open();
      await pick('quality');

      await type('Up to … vacancies', '50');

      expect(notes()).toEqual([]);
    });

    it('name the vacancy limit of a step when the money runs out before it', async () => {
      await open();
      await pick('quality');

      await type('Up to … vacancies', '60');

      expect(notes()).toEqual([
        'With this choice a run stops at its limit of $2.00 before all 60 vacancies are evaluated.',
      ]);
    });

    it.each(['', '0'])('say nothing of the limit when the field holds "%s"', async (value) => {
      await open();
      await pick('quality');

      await type('Stop at … $', value);

      expect(notes()).toEqual([]);
    });
  });

  describe('limits', () => {
    function limit(label: string): HTMLInputElement {
      return [...element.querySelectorAll<HTMLInputElement>('.limits input')].find((input) =>
        text(input.parentElement).startsWith(label),
      )!;
    }

    function errorOf(input: HTMLInputElement): string {
      return text(element.querySelector(`#${input.getAttribute('aria-describedby')}`));
    }

    it.each([
      ['Up to … vacancies a step', '0', 'Allowed: a whole number from 1 to 1000.'],
      ['Up to … vacancies a step', '1001', 'Allowed: a whole number from 1 to 1000.'],
      ['Up to … vacancies a step', '1.5', 'Allowed: a whole number from 1 to 1000.'],
      ['Stop at … $ a run (empty: no limit)', '-1', 'Allowed: up to 1000, or empty for no limit.'],
      [
        'Stop at … $ a run (empty: no limit)',
        '1001',
        'Allowed: up to 1000, or empty for no limit.',
      ],
    ])('explain an invalid value of %s at the field', async (label, value, error) => {
      await open();

      await type(label, value);

      expect(limit(label).getAttribute('aria-invalid')).toBe('true');
      expect(errorOf(limit(label))).toBe(error);
    });

    it('keep Save disabled at a fraction of a vacancy', async () => {
      await open();

      await type('Up to … vacancies a step', '1.5');

      expect(saveButton().disabled).toBe(true);
    });

    it('drop the explanation once the value is valid again', async () => {
      await open();
      await type('Stop at … $', '-1');

      await type('Stop at … $', '');

      expect(costField().hasAttribute('aria-invalid')).toBe(false);
      expect(costField().hasAttribute('aria-describedby')).toBe(false);
      expect(element.querySelector('.limits .notice-error')).toBeNull();
    });

    /** What Chromium makes of a pasted `abc`: the letters are dropped, the field is empty and reads as valid. */
    async function pasteLetters(): Promise<void> {
      costField().value = '';
      costField().dispatchEvent(
        new InputEvent('input', { inputType: 'insertFromPaste', bubbles: true }),
      );
      await fixture.whenStable();
    }

    it('refuse text that leaves the field empty instead of dropping the limit', async () => {
      await open(CHECKED, ACCEPTED_KEY, limited(5));

      await pasteLetters();
      await save();

      expect(errorOf(costField())).toBe('Allowed: up to 1000, or empty for no limit.');
      expect(saveButton().disabled).toBe(true);
      http.expectNone({ method: 'PUT', url: '/api/model/settings' });
    });

    it.each(['Backspace', 'Delete'])(
      'take %s on a field emptied that way as no limit',
      async (key) => {
        await open(CHECKED, ACCEPTED_KEY, limited(5));
        await pasteLetters();

        costField().dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
        await fixture.whenStable();
        await save();

        expect(element.querySelector('.limits .notice-error')).toBeNull();
        const put = http.expectOne({ method: 'PUT', url: '/api/model/settings' });
        expect(put.request.body).toEqual(limited(0));
        put.flush(limited(0));
        await vi.waitFor(() => expect(text(element.querySelector('.notice-ok'))).toBe('Saved.'));
        pipelineReads().forEach((read) => read.flush(PIPELINE));
      },
    );

    it('put the stored limit back into a field emptied that way on Discard', async () => {
      await open(CHECKED, ACCEPTED_KEY, limited(5));
      await pasteLetters();

      button('Discard').click();
      await fixture.whenStable();

      expect(costField().value).toBe('5');
      expect(element.querySelector('.limits .notice-error')).toBeNull();
    });

    it('show no money limit as an empty field with nothing to save', async () => {
      await open(CHECKED, ACCEPTED_KEY, limited(0));

      expect(costField().value).toBe('');
      expect(costField().required).toBe(false);
      expect(element.querySelector('.savebar .bar')).toBeNull();
    });

    it.each([
      [2, '', 0, ''],
      [0, '5', 5, '5'],
    ])(
      'save a limit of %s changed to "%s" as %s and show "%s"',
      async (stored, typed, sent, shown) => {
        await open(CHECKED, ACCEPTED_KEY, limited(stored));

        await type('Stop at … $', typed);
        await save();
        const put = http.expectOne({ method: 'PUT', url: '/api/model/settings' });
        expect(put.request.body).toEqual(limited(sent));
        put.flush(limited(sent));
        await vi.waitFor(() => expect(text(element.querySelector('.notice-ok'))).toBe('Saved.'));

        expect(costField().value).toBe(shown);
        pipelineReads().forEach((read) => read.flush(PIPELINE));
      },
    );
  });

  describe('foot', () => {
    it('says the spend of the last 30 days beside the prices', async () => {
      await open();

      expect(foot()).toBe('Last 30 days: $4.12, 7 runs.');
      expect(element.querySelector('.foot .what')!.getAttribute('aria-description')).toBe(
        'At the prices of 5 Dec 2026; the bill is in the Anthropic console.',
      );
    });

    it('says when no run went in the last 30 days', async () => {
      await open(CHECKED, ACCEPTED_KEY, SETTINGS, { ...USAGE, runs: 0, costUsd: 0 });

      expect(foot()).toContain('Last 30 days: no runs.');
    });

    it('shows a dash for the spend when a run used a model without a price', async () => {
      await open(CHECKED, ACCEPTED_KEY, SETTINGS, { ...USAGE, unpricedRuns: 1 });

      expect(foot()).toContain('Last 30 days: —, 7 runs.');
    });

    it('leaves the foot out when the spend cannot be read', async () => {
      TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
      http = TestBed.inject(HttpTestingController);
      fixture = TestBed.createComponent(AiPage);
      element = fixture.nativeElement;
      TestBed.tick();
      http.expectOne('/api/model/settings').flush(SETTINGS);
      http.expectOne('/api/model/key').flush(ACCEPTED_KEY);
      http.expectOne('/api/model/choices').flush(CHECKED);
      http.expectOne('/api/model/usage').flush(null, { status: 503, statusText: 'Unavailable' });
      await fixture.whenStable();

      expect(element.querySelector('.foot')).toBeNull();
      expect(element.querySelector('[role=alert]')).toBeNull();
    });
  });

  describe('the model of CV advice', () => {
    const WHY = 'The recommendations are written by the strong model of the tier above.';
    const MANUAL: ModelSettings = {
      ...SETTINGS,
      mode: 'manual',
      tier: null,
      smallModel: HAIKU,
      largeModel: SONNET,
    };

    function named(): string {
      return text(element.querySelector('#ai-advice-model'));
    }

    function tip(): string | null {
      return checkbox('CV advice').closest('label')!.getAttribute('aria-description');
    }

    function described(): string {
      return checkbox('CV advice')
        .getAttribute('aria-describedby')!
        .split(' ')
        .map((id) => text(element.querySelector(`#${id}`)))
        .join(' ');
    }

    async function choose(field: string, value: string): Promise<void> {
      const control = element.querySelector<HTMLInputElement>(field)!;
      control.value = value;
      control.dispatchEvent(new Event('input'));
      control.dispatchEvent(new Event('change'));
      await fixture.whenStable();
    }

    it.each([
      ['economy', 'Sonnet 5.5'],
      ['balanced', 'Opus 5.5'],
      ['quality', 'Opus 5.5'],
    ])('is the strong model of the tier above the unsaved %s', async (value, name) => {
      await open();

      await pick(value);

      expect(named()).toBe(name);
    });

    it.each(['economy', 'balanced'])('is explained in the tooltip under %s', async (value) => {
      await open();

      await pick(value);

      expect(tip()).toContain('to Anthropic for recommendations.');
      expect(tip()).toContain(WHY);
    });

    it.each(['quality', 'manual'])('needs no explanation under %s', async (value) => {
      await open();

      await pick(value);

      expect(tip()).toContain('to Anthropic for recommendations.');
      expect(tip()).not.toContain(WHY);
    });

    it('describes the switch, which keeps its name, with the model and why', async () => {
      await open();

      expect(text(checkbox('CV advice').closest('label'))).toBe('CV advice');
      expect(described()).toContain('Opus 5.5');
      expect(described()).toContain(WHY);
    });

    it('is the stand-in when the key may not use the first model of the tier above', async () => {
      await open(
        checked(
          [HAIKU, SONNET],
          [
            tier('economy', HAIKU, HAIKU),
            tier('balanced', HAIKU, SONNET),
            tier('quality', SONNET, SONNET, { large: OPUS }),
          ],
        ),
      );

      expect(named()).toBe('Sonnet 5.5');
    });

    it('is not named when the tier above has no model', async () => {
      await open(
        checked(
          [HAIKU],
          [
            tier('economy', HAIKU, HAIKU),
            tier('balanced', null, null),
            tier('quality', null, null),
          ],
        ),
      );
      await pick('economy');

      expect(named()).toBe('');
    });

    it('is the strong model chosen under Manual, before Save', async () => {
      await open(CHECKED, ACCEPTED_KEY, MANUAL);
      expect(named()).toBe('Sonnet 5.5');

      await choose('#ai-large', OPUS);

      expect(named()).toBe('Opus 5.5');
    });

    it('is not named under Manual while no strong model is chosen', async () => {
      await open(EXPECTED, KEY, MANUAL);

      await choose('#ai-large', '');

      expect(named()).toBe('');
    });

    it('is not named under Manual when the key may not use the saved model', async () => {
      await open(CHECKED, ACCEPTED_KEY, { ...MANUAL, largeModel: 'claude-opus-4' });

      expect(named()).toBe('');
    });

    it('is not named with the switch off', async () => {
      await open();

      await toggle('CV advice');

      expect(named()).toBe('');
    });
  });

  describe('Manual', () => {
    it('starts from the models of the tier chosen before', async () => {
      await open();
      await pick('quality');

      await pick('manual');

      expect(element.querySelector<HTMLSelectElement>('#ai-small')!.value).toBe(SONNET);
      expect(element.querySelector<HTMLSelectElement>('#ai-large')!.value).toBe(OPUS);
      expect(text(element.querySelector('.manualrow'))).toBe('Manual ≈ $3.84 per 100, first run');
    });

    it('offers fields for the ids before a check', async () => {
      await open(EXPECTED, KEY);

      await pick('manual');

      expect(element.querySelector('input#ai-small')).not.toBeNull();
    });

    it('marks a saved model the key may not use', async () => {
      await open(CHECKED, ACCEPTED_KEY, {
        ...SETTINGS,
        mode: 'manual',
        tier: null,
        smallModel: HAIKU,
        largeModel: 'claude-opus-4',
      });

      expect(element.querySelector<HTMLSelectElement>('#ai-large')!.value).toBe('claude-opus-4');
      expect(text(element.querySelector('.note.bad'))).toBe(
        'Model claude-opus-4 is not available to this key.',
      );
      expect(text(element.querySelector('.manualrow'))).toContain('— price unknown');
    });
  });

  describe('Save', () => {
    const PUT = { method: 'PUT', url: '/api/model/settings' };
    const sent = () => vi.waitFor(() => http.expectOne(PUT));

    async function pickedInDocument(): Promise<void> {
      await open();
      document.body.appendChild(element);
      await pick('economy');
    }

    describe('pressed twice while it runs', () => {
      afterEach(() => element.remove());

      it('sends one request, keeps the focus on Save and the choice after a 500', async () => {
        await pickedInDocument();

        const put = await pressSaveTwice(element, sent);
        put.flush(null, { status: 500, statusText: 'Down' });

        await expectSaveBarIdle(element);
        expect(radio('economy').checked).toBe(true);
        expect(element.querySelector('fieldset')!.disabled).toBe(false);
      });

      it('leaves the focus in the bar after a 409', async () => {
        await pickedInDocument();

        const put = await pressSaveTwice(element, sent);
        flushProblem(put, 409, 'AI settings changed since they were read, or are gone');
        await fixture.whenStable();

        expectFocusInSaveBar(element);
        expect(radio('economy').checked).toBe(true);
      });
    });

    it('sends the tier without models and takes the stored version', async () => {
      await open(CHECKED, ACCEPTED_KEY, {
        ...SETTINGS,
        mode: 'manual',
        tier: null,
        smallModel: HAIKU,
        largeModel: SONNET,
      });
      await pick('economy');

      await save();
      expect(text(saveButton())).toBe('Saving…');
      expect(element.querySelector('fieldset')!.disabled).toBe(true);
      const put = http.expectOne({ method: 'PUT', url: '/api/model/settings' });
      expect(put.request.body).toEqual({ ...SETTINGS, tier: 'economy' });
      put.flush({ ...SETTINGS, tier: 'economy', version: 5 });
      await vi.waitFor(() => expect(text(element.querySelector('.notice-ok'))).toBe('Saved.'));

      expect(element.querySelector('.savebar .bar')).toBeNull();
      pipelineReads().forEach((read) => read.flush(PIPELINE));
    });

    it('sends Manual with its two models and no tier', async () => {
      await open();
      await pick('manual');

      await save();

      expect(http.expectOne({ method: 'PUT', url: '/api/model/settings' }).request.body).toEqual({
        ...SETTINGS,
        mode: 'manual',
        tier: null,
        smallModel: HAIKU,
        largeModel: SONNET,
      });
    });

    it('sends CV advice switched off', async () => {
      await open();

      await toggle('CV advice');
      await save();

      expect(http.expectOne({ method: 'PUT', url: '/api/model/settings' }).request.body).toEqual({
        ...SETTINGS,
        cvAdvice: false,
      });
    });

    it('opens with CV advice as stored', async () => {
      await open(CHECKED, ACCEPTED_KEY, { ...SETTINGS, cvAdvice: false });

      expect(checkbox('CV advice').checked).toBe(false);
      expect(checkbox('CV advice').parentElement!.getAttribute('aria-description')).toContain(
        'Send the text of your CV (without e-mail, phone and links) to Anthropic for recommendations.',
      );
    });

    it('reads the pipeline again once the settings are saved, so the play button follows them', async () => {
      await open();
      await pick('economy');

      await save();
      http
        .expectOne({ method: 'PUT', url: '/api/model/settings' })
        .flush({ ...SETTINGS, tier: 'economy' });
      await fixture.whenStable();
      TestBed.tick();

      expect(pipelineReads().filter((read) => !read.cancelled)).toHaveLength(1);
      http.match(() => true);
    });

    it.each([409, 400, 503] as const)(
      'does not read the pipeline again when saving answers %i',
      async (status) => {
        await open();
        await pick('economy');

        await save();
        flushProblem(
          http.expectOne({ method: 'PUT', url: '/api/model/settings' }),
          status,
          'Refused.',
        );
        await fixture.whenStable();
        TestBed.tick();

        expect(pipelineReads()).toHaveLength(0);
        http.match(() => true);
      },
    );

    it('does not read the pipeline again when the network fails', async () => {
      await open();
      await pick('economy');

      await save();
      http
        .expectOne({ method: 'PUT', url: '/api/model/settings' })
        .error(new ProgressEvent('error'));
      await fixture.whenStable();
      TestBed.tick();

      expect(pipelineReads()).toHaveLength(0);
      http.match(() => true);
    });

    it('keeps the choices over a stale save and puts them on top of the stored ones', async () => {
      await open();
      document.body.appendChild(element);
      await pick('economy');

      await save();
      flushProblem(
        http.expectOne({ method: 'PUT', url: '/api/model/settings' }),
        409,
        'AI settings changed since they were read, or are gone',
      );
      await fixture.whenStable();

      const line = await vi.waitFor(() => {
        TestBed.tick();
        const shown = element.querySelector<HTMLElement>('app-save-bar app-save-conflict');
        expect(shown).not.toBeNull();
        return shown!;
      });
      expect(radio('economy').checked).toBe(true);
      expect(text(line.querySelector('.text'))).toBe(
        'AI settings changed since they were read, or are gone',
      );
      expect(document.activeElement).toBe(line);
      expect(saveButton().disabled).toBe(true);

      line.querySelector('button')!.click();
      await vi.waitFor(() =>
        http.expectOne('/api/model/settings').flush({ ...SETTINGS, briefs: false, version: 6 }),
      );
      await fixture.whenStable();

      expect(radio('economy').checked).toBe(true);
      expect(checkbox('Company briefs').checked).toBe(false);
      expect(document.activeElement).toBe(element.querySelector('.notice-ok'));
      await save();
      expect(http.expectOne({ method: 'PUT', url: '/api/model/settings' }).request.body).toEqual({
        ...SETTINGS,
        tier: 'economy',
        briefs: false,
        version: 6,
      });
      element.remove();
    });
  });

  it('says a read failed and reads again on Retry', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AiPage);
    element = fixture.nativeElement;
    TestBed.tick();
    http.expectOne('/api/model/settings').flush(null, { status: 503, statusText: 'Down' });
    http.expectOne('/api/model/key').flush(NO_KEY);
    http.expectOne('/api/model/choices').flush(EXPECTED);
    http.expectOne('/api/model/usage').flush(USAGE);
    await fixture.whenStable();

    expect(text(element.querySelector('[role=alert] .text'))).toMatch(
      /^Could not read the settings of AI: /,
    );
    element.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
    TestBed.tick();
    http.expectOne('/api/model/settings').flush(SETTINGS);
    http.expectOne('/api/model/key').flush(NO_KEY);
    http.expectOne('/api/model/choices').flush(EXPECTED);
    http.expectOne('/api/model/usage').flush(USAGE);
    await fixture.whenStable();

    expect(element.querySelector('[role=alert]')).toBeNull();
    expect(tierRows()).toHaveLength(4);
  });

  it('reads the choices again when the key changes', async () => {
    await open(EXPECTED, NO_KEY);
    const field = element.querySelector<HTMLInputElement>('input[type=password]')!;
    field.value = 'sk-ant-api03-invented-key-Xq7d';
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    element.querySelector('.key-form')!.dispatchEvent(new Event('submit'));
    http.expectOne({ method: 'PUT', url: '/api/model/key' }).flush(ACCEPTED_KEY);
    const read = await vi.waitFor(() => {
      TestBed.tick();
      return http.expectOne((request) => request.url === '/api/model/choices');
    });
    read.flush(CHECKED);
    pipelineReads().forEach((read) => read.flush(PIPELINE));
    await fixture.whenStable();

    expect(tierTips()[1]).not.toContain('expected');
  });

  it('reads the pipeline again once the key is saved, so the play button follows it', async () => {
    await open(EXPECTED, NO_KEY);
    const field = element.querySelector<HTMLInputElement>('input[type=password]')!;
    field.value = 'sk-ant-api03-invented-key-Xq7d';
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    element.querySelector('.key-form')!.dispatchEvent(new Event('submit'));
    http.expectOne({ method: 'PUT', url: '/api/model/key' }).flush(ACCEPTED_KEY);
    await vi.waitFor(() => {
      TestBed.tick();
      expect(pipelineReads()).toHaveLength(1);
    });
    http.match(() => true);
  });

  it('reads the pipeline again once the key is deleted', async () => {
    await open();
    button('Delete').click();
    await fixture.whenStable();
    element.querySelectorAll<HTMLButtonElement>('app-confirm button')[1].click();
    await fixture.whenStable();

    http.expectOne({ method: 'DELETE', url: '/api/model/key' }).flush(NO_KEY);
    await vi.waitFor(() => {
      TestBed.tick();
      expect(http.match('/api/pipeline')).toHaveLength(1);
    });
    http.match(() => true);
  });
});
