import { clearDraft, DRAFT_KEY, readDraft, writeDraft } from './onboarding-draft';

describe('The draft of Onboarding', () => {
  afterEach(() => localStorage.clear());

  it('reads back what it wrote, under the key of its format', () => {
    writeDraft(localStorage, { page: 3, reached: 5, language: 'de', country: 'CH' });

    expect(JSON.parse(localStorage.getItem(DRAFT_KEY)!)).toEqual({
      version: 1,
      page: 3,
      reached: 5,
      language: 'de',
      country: 'CH',
    });
    expect(readDraft(localStorage)).toEqual({
      page: 3,
      reached: 5,
      language: 'de',
      country: 'CH',
      answers: null,
    });
  });

  it('is none when nothing was written', () => {
    expect(readDraft(localStorage)).toBeNull();
  });

  it.each([
    ['another version', { version: 2, page: 3, reached: 3, language: 'en', country: 'CH' }],
    ['no version', { page: 3, reached: 3, language: 'en', country: 'CH' }],
    ['a page past the last', { version: 1, page: 11, reached: 11, language: 'en', country: 'CH' }],
    ['an unknown language', { version: 1, page: 2, reached: 2, language: 'fr', country: 'CH' }],
    ['no country', { version: 1, page: 2, reached: 2, language: 'en' }],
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

  it('counts the farthest page seen from the page open at least', () => {
    localStorage.setItem(
      DRAFT_KEY,
      JSON.stringify({ version: 1, page: 4, reached: 2, language: 'en', country: 'CH' }),
    );

    expect(readDraft(localStorage)?.reached).toBe(4);
  });

  it('is gone once cleared', () => {
    writeDraft(localStorage, { page: 3, reached: 5, language: 'de', country: 'CH' });

    clearDraft(localStorage);

    expect(localStorage.getItem(DRAFT_KEY)).toBeNull();
  });
});
