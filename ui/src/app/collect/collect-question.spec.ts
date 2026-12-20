import { SourceConfig } from '../api/source';
import { collectQuestion, collectRequest } from './collect-question';
import { at, source } from './test-data';
import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';

const F = new Formats('en-GB');

const NOON = new Date(at(12));
const LIVE = { source: null, dryRun: false };
const LIMITS = source('x').limits;

const JOBS_CH = source('jobsch', {
  keywords: ['java', 'kotlin'],
  locations: [
    { query: 'Bern', placeId: null },
    { query: 'Zurich', placeId: null },
  ],
  badge: { name: 'jobs.ch', letter: 'J', color: '#e30613' },
});
const SWISSDEVJOBS = source('swissdevjobs', {
  keywords: ['java'],
  limits: { ...LIMITS, pagesPerQuery: 1, textsPerRun: 10 },
});
const LINKEDIN_PAUSED = source('linkedin', {
  keywords: ['java'],
  badge: { name: 'LinkedIn', letter: 'in', color: '#0a66c2' },
  nextRunAt: at(18),
  nextRunReason: 'blocked',
  blockedInARow: 2,
  blockedSearchPage: null,
  textsWaiting: 0,
  cardCheck: false,
});

function sourceWith(overrides: Partial<SourceConfig>): SourceConfig {
  return source('jobsch', { keywords: ['java'], ...overrides });
}

describe('collectQuestion', () => {
  it('counts every enabled source and the pages, texts and checks each may request', () => {
    expect(collectQuestion({ t: en, f: F }, [JOBS_CH, SWISSDEVJOBS], LIVE, NOON)).toEqual({
      title: 'Collect from 2 sources, up to 341 requests?',
      text: '',
      confirm: 'Collect',
      force: false,
    });
  });

  it('leaves out sources that are off or have no adapter', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });
    const unknown = source('unknown', { adapter: false, keywords: ['java'] });

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, off, unknown], LIVE, NOON).title).toBe(
      'Collect from swissdevjobs, up to 21 requests?',
    );
  });

  it('names a paused source and does not count its requests', () => {
    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, LINKEDIN_PAUSED], LIVE, NOON)).toEqual({
      title: 'Collect from swissdevjobs, up to 21 requests?',
      text: 'LinkedIn is paused until 18:00: the site blocked the last 2 attempts.',
      confirm: 'Collect',
      force: false,
    });
  });

  it('gives the day of a pause that ends on another day', () => {
    const tomorrow = sourceWith({ nextRunAt: at(9, 10, 17), nextRunReason: 'interval' });

    expect(collectQuestion({ t: en, f: F }, [tomorrow], LIVE, NOON).text).toBe(
      'jobsch is paused until 17 Nov 2026, 09:10: at least 1 hour must pass between two runs.',
    );
  });

  it.each([
    ['for one source, live', { source: 'jobsch', dryRun: false }],
    ['for one source, dry', { source: 'jobsch', dryRun: true }],
    ['for every source, live', LIVE],
    ['for every source, dry', { source: null, dryRun: true }],
  ])('says that the interval holds a paused source %s', (_, ask) => {
    const held = sourceWith({ nextRunAt: at(18), nextRunReason: 'interval' });

    expect(collectQuestion({ t: en, f: F }, [held], ask, NOON).text).toBe(
      'jobsch is paused until 18:00: at least 1 hour must pass between two runs.',
    );
  });

  it.each([
    [120, '2 hours'],
    [90, '90 minutes'],
  ])('writes a minimum interval of %i minutes as %s', (minIntervalMinutes, length) => {
    const held = sourceWith({
      nextRunAt: at(18),
      nextRunReason: 'interval',
      limits: { ...LIMITS, minIntervalMinutes },
    });

    expect(collectQuestion({ t: en, f: F }, [held], LIVE, NOON).text).toBe(
      `jobsch is paused until 18:00: at least ${length} must pass between two runs.`,
    );
  });

  it.each([
    ['no reason', { nextRunReason: null }],
    ['blocks without their count', { nextRunReason: 'blocked' as const, blockedInARow: null }],
  ])('says only until when a source is paused that has %s', (_, reason) => {
    const held = sourceWith({ nextRunAt: at(18), ...reason });

    expect(collectQuestion({ t: en, f: F }, [held], LIVE, NOON).text).toBe(
      'jobsch is paused until 18:00.',
    );
  });

  it('counts a pause that is over as no pause', () => {
    const rested = sourceWith({ nextRunAt: at(11), nextRunReason: 'interval' });

    expect(collectQuestion({ t: en, f: F }, [rested], LIVE, NOON).title).toBe(
      'Collect from jobsch, up to 230 requests?',
    );
  });

  it('counts no more than the budget left today', () => {
    const nearlySpent = sourceWith({ requestsToday: 390 });

    expect(collectQuestion({ t: en, f: F }, [nearlySpent], LIVE, NOON).title).toBe(
      'Collect from jobsch, up to 10 requests?',
    );
  });

  it('names a source with its budget spent', () => {
    const spent = sourceWith({ requestsToday: 400 });

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, spent], LIVE, NOON).text).toBe(
      'jobsch has no requests left today.',
    );
  });

  it('asks a dry run for the pages of its searches only', () => {
    expect(
      collectQuestion({ t: en, f: F }, [JOBS_CH], { source: null, dryRun: true }, NOON),
    ).toEqual({
      title: 'Search jobs.ch without saving, up to 120 requests?',
      text: '',
      confirm: 'Search',
      force: false,
    });
  });

  it('asks for the one source picked, even one that is off', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });

    expect(
      collectQuestion({ t: en, f: F }, [JOBS_CH, off], { source: 'off', dryRun: false }, NOON)
        .title,
    ).toBe('Collect from off, up to 230 requests?');
  });

  it('forces the start when every source picked is paused', () => {
    expect(collectQuestion({ t: en, f: F }, [LINKEDIN_PAUSED], LIVE, NOON)).toEqual({
      title: 'Collect from LinkedIn, up to 230 requests?',
      text: 'LinkedIn is paused until 18:00: the site blocked the last 2 attempts.',
      confirm: 'Start anyway',
      force: true,
    });
  });

  it('forces the one source its message starts anyway, live or dry', () => {
    const interval = sourceWith({ nextRunAt: at(18), nextRunReason: 'interval' });
    const ask = { source: 'jobsch', dryRun: true, force: true };

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, interval], ask, NOON)).toEqual({
      title: 'Search jobsch without saving, up to 30 requests?',
      text: 'jobsch is paused until 18:00: at least 1 hour must pass between two runs.',
      confirm: 'Start anyway',
      force: true,
    });
  });

  it('says one block as the last attempt', () => {
    const blockedOnce = { ...LINKEDIN_PAUSED, blockedInARow: 1 };

    expect(collectQuestion({ t: en, f: F }, [blockedOnce], LIVE, NOON).text).toBe(
      'LinkedIn is paused until 18:00: the site blocked the last attempt.',
    );
  });

  it('counts only the paused sources with budget when it forces', () => {
    const spent = sourceWith({ requestsToday: 400 });

    const question = collectQuestion({ t: en, f: F }, [LINKEDIN_PAUSED, spent], LIVE, NOON);

    expect(question.title).toBe('Collect from LinkedIn, up to 230 requests?');
    expect(question.text).toContain('jobsch has no requests left today.');
    expect(question.force).toBe(true);
  });

  it.each([
    ['in an ordinary start', LIVE],
    ['in a forced one', { source: 'linkedin', dryRun: false, force: true }],
  ])('offers no start of a paused source without budget %s', (_, ask) => {
    const spent = { ...LINKEDIN_PAUSED, requestsToday: 400 };

    expect(collectQuestion({ t: en, f: F }, [spent], ask, NOON)).toEqual({
      title: 'No source sends requests now',
      text: 'LinkedIn is paused until 18:00: the site blocked the last 2 attempts. LinkedIn has no requests left today.',
      confirm: null,
      cancel: 'Close',
      force: false,
    });
  });

  it('offers no start when no source is enabled', () => {
    const question = collectQuestion({ t: en, f: F }, [], LIVE, NOON);

    expect(question.text).toBe('No source is enabled.');
    expect(question.confirm).toBeNull();
  });

  it('names the source of a forced start when the sources could not be read', () => {
    const ask = { source: 'linkedin', name: 'LinkedIn', dryRun: false, force: true };

    expect(collectQuestion({ t: en, f: F }, null, ask, NOON)).toEqual({
      title: 'Collect from LinkedIn?',
      text: 'The sources could not be read, so how many requests it sends is not known.',
      confirm: 'Start anyway',
      force: true,
    });
  });

  it('still asks when the sources could not be read', () => {
    expect(collectQuestion({ t: en, f: F }, null, LIVE, NOON)).toEqual({
      title: 'Collect from every enabled source?',
      text: 'The sources could not be read, so how many requests it sends is not known.',
      confirm: 'Collect',
      force: false,
    });
  });
});

describe('collectQuestion, a source without keywords', () => {
  const WORDLESS = source('tecnoempleo', {
    badge: { name: 'Tecnoempleo', letter: 'T', color: '#00529b' },
  });
  const LOADS =
    'Tecnoempleo has no keywords: it finds nothing new and only loads waiting texts and checks stored vacancies.';
  const NOTHING = 'Tecnoempleo has no keywords, so it finds nothing new.';

  it('says what a live run of it still does and counts its requests as before', () => {
    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, WORDLESS], LIVE, NOON)).toEqual({
      title: 'Collect from 2 sources, up to 221 requests?',
      text: LOADS,
      confirm: 'Collect',
      force: false,
    });
  });

  it('says only that a dry run of it finds nothing', () => {
    const ask = { source: 'tecnoempleo', dryRun: true };

    expect(collectQuestion({ t: en, f: F }, [WORDLESS], ask, NOON).text).toBe(NOTHING);
  });

  it('keeps it apart from the budget spent', () => {
    const spent = { ...WORDLESS, requestsToday: WORDLESS.limits.requestsPerDay };

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, spent], LIVE, NOON).text).toBe(
      `Tecnoempleo has no requests left today. ${NOTHING}`,
    );
  });

  it('says nothing of loading for a paused one the start leaves out', () => {
    const paused = { ...WORDLESS, nextRunAt: at(18) };

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, paused], LIVE, NOON).text).toBe(
      `Tecnoempleo is paused until 18:00. ${NOTHING}`,
    );
  });

  it('says what a forced start of a paused one does', () => {
    const paused = { ...WORDLESS, nextRunAt: at(18) };

    expect(collectQuestion({ t: en, f: F }, [paused], LIVE, NOON).text).toBe(
      `Tecnoempleo is paused until 18:00. ${LOADS}`,
    );
  });

  it('adds no note to a source without an adapter', () => {
    const unknown = source('careers', { adapter: false });

    expect(
      collectQuestion({ t: en, f: F }, [unknown], { source: 'careers', dryRun: false }, NOON).text,
    ).toBe('');
  });
});

describe('collectRequest', () => {
  it('sends force only for a question that forces', () => {
    const ordinary = collectQuestion({ t: en, f: F }, [JOBS_CH], LIVE, NOON);
    const forced = collectQuestion({ t: en, f: F }, [LINKEDIN_PAUSED], LIVE, NOON);

    expect(collectRequest(LIVE, ordinary)).toEqual({ source: null, dryRun: false });
    expect(collectRequest(LIVE, forced)).toEqual({ source: null, dryRun: false, force: true });
  });
});

describe('collectQuestion in Russian', () => {
  const RU = { t: ru, f: new Formats('ru') };

  it('counts sources and requests in the forms of their numbers', () => {
    expect(collectQuestion(RU, [JOBS_CH, SWISSDEVJOBS], LIVE, NOON)).toEqual({
      title: 'Собрать: 2 источника, не больше 341 запроса?',
      text: '',
      confirm: 'Собрать',
      force: false,
    });
  });

  it('names a paused source with the time it is paused until', () => {
    expect(collectQuestion(RU, [SWISSDEVJOBS, LINKEDIN_PAUSED], LIVE, NOON).text).toBe(
      'LinkedIn на паузе до 18:00: сайт заблокировал последние 2 попытки.',
    );
  });

  it.each([
    [1, '1 минуты'],
    [60, '1 часа'],
    [120, '2 часов'],
    [90, '90 минут'],
  ])('says the minimum interval of %i minutes as «%s»', (minIntervalMinutes, length) => {
    const held = sourceWith({
      nextRunAt: at(18),
      nextRunReason: 'interval',
      limits: { ...LIMITS, minIntervalMinutes },
    });

    expect(collectQuestion(RU, [held], LIVE, NOON).text).toBe(
      `jobsch на паузе до 18:00: между запусками должно пройти не меньше ${length}.`,
    );
  });
});

describe('collectQuestion in German', () => {
  const DE = { t: de, f: new Formats('de') };

  it.each([
    [60, '1 Stunde'],
    [120, '2 Stunden'],
    [90, '90 Minuten'],
  ])('says the minimum interval of %i minutes as "%s"', (minIntervalMinutes, length) => {
    const held = sourceWith({
      nextRunAt: at(18),
      nextRunReason: 'interval',
      limits: { ...LIMITS, minIntervalMinutes },
    });

    expect(collectQuestion(DE, [held], LIVE, NOON).text).toBe(
      `jobsch pausiert bis 18:00: Der Mindestabstand zwischen zwei Läufen ist ${length}.`,
    );
  });
});
