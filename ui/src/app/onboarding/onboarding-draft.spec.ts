import { clearDraft, DRAFT_KEY, DRAFT_V1_KEY, readDraft, writeDraft } from './onboarding-draft';

describe('The draft of Onboarding', () => {
  afterEach(() => localStorage.clear());

  it('reads back what it wrote, under the key of its format', () => {
    writeDraft(localStorage, { page: 3, reached: 5, language: 'de', countries: ['CH', 'ES'] });

    expect(JSON.parse(localStorage.getItem(DRAFT_KEY)!)).toEqual({
      version: 2,
      page: 3,
      reached: 5,
      language: 'de',
      countries: ['CH', 'ES'],
    });
    expect(readDraft(localStorage)).toEqual({
      page: 3,
      reached: 5,
      language: 'de',
      countries: ['CH', 'ES'],
      answers: null,
    });
  });

  it('is none when nothing was written', () => {
    expect(readDraft(localStorage)).toBeNull();
  });

  it.each([
    ['another version', { version: 1, page: 3, reached: 3, language: 'en', country: 'CH' }],
    ['no version', { page: 3, reached: 3, language: 'en', countries: ['CH', 'ES'] }],
    [
      'a page past the last',
      { version: 2, page: 11, reached: 11, language: 'en', countries: ['CH', 'ES'] },
    ],
    [
      'an unknown language',
      { version: 2, page: 2, reached: 2, language: 'fr', countries: ['CH', 'ES'] },
    ],
    ['no countries', { version: 2, page: 2, reached: 2, language: 'en' }],
    [
      'a country of the first format',
      { version: 2, page: 2, reached: 2, language: 'en', country: 'CH' },
    ],
    ['not an object', 'page 3'],
  ])('drops a draft with %s', (_, stored) => {
    localStorage.setItem(DRAFT_KEY, JSON.stringify(stored));

    expect(readDraft(localStorage)).toBeNull();
    expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
  });

  it('drops a draft that is not JSON', () => {
    localStorage.setItem(DRAFT_KEY, '{page');

    expect(readDraft(localStorage)).toBeNull();
    expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
  });

  it.each<[string, Record<string, unknown>, string | null]>([
    ['no choice', {}, null],
    ['an unknown one', { chosenMode: 'cloud' }, null],
    ['the agent page 8 opened with before', { mode: 'agent' }, null],
    ['the built-in evaluation chosen before', { mode: 'builtin' }, 'builtin'],
    ['the agent chosen', { chosenMode: 'agent' }, 'agent'],
  ])('reads the choice of page 8 from a draft with %s', (_, stored, chosen) => {
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({
        version: 2,
        page: 8,
        reached: 8,
        language: 'en',
        countries: ['CH'],
        answers: {
          keywords: [],
          ownKeywords: [],
          passOff: [],
          passPicked: [],
          ownPass: [],
          fail: [],
          ownFail: [],
          rules: null,
          points: null,
          notes: null,
          ...stored,
        },
      }),
    );

    expect(readDraft(localStorage)?.answers?.chosenMode).toBe(chosen);
  });

  it('counts the farthest page seen from the page open at least', () => {
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({ version: 2, page: 4, reached: 2, language: 'en', countries: ['CH'] }),
    );

    expect(readDraft(localStorage)?.reached).toBe(4);
  });

  it('reads a draft of one country once as the current format and removes it', () => {
    localStorage.setItem(
      DRAFT_V1_KEY,
      JSON.stringify({ version: 1, page: 5, reached: 6, language: 'ru', country: 'CH' }),
    );

    expect(readDraft(localStorage)).toEqual({
      page: 5,
      reached: 6,
      language: 'ru',
      countries: ['CH'],
      answers: null,
    });
    expect(localStorage.getItem(DRAFT_V1_KEY)).toBeNull();
  });

  it('keeps a draft of one country through a reload without a change', () => {
    localStorage.setItem(
      DRAFT_V1_KEY,
      JSON.stringify({ version: 1, page: 5, reached: 6, language: 'ru', country: 'CH' }),
    );

    const first = readDraft(localStorage);

    expect(readDraft(localStorage)).toEqual(first);
    expect(readDraft(localStorage)?.page).toBe(5);
    expect(JSON.parse(localStorage.getItem(DRAFT_KEY)!)).toMatchObject({
      version: 2,
      countries: ['CH'],
    });
  });

  it('drops a broken draft of the first format', () => {
    localStorage.setItem(DRAFT_V1_KEY, JSON.stringify({ version: 1, page: 5, reached: 6 }));

    expect(readDraft(localStorage)).toBeNull();
    expect(localStorage.getItem(DRAFT_V1_KEY)).toBeNull();
  });

  it('is gone once cleared', () => {
    writeDraft(localStorage, { page: 3, reached: 5, language: 'de', countries: ['CH', 'ES'] });

    clearDraft(localStorage);

    expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
  });
});
