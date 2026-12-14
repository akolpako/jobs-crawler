import { SourceConfig } from '../api/source';
import { collectQuestion } from './collect-question';
import { at, source } from './test-data';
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
const LINKEDIN_RESTING = source('linkedin', {
  keywords: ['java'],
  badge: { name: 'LinkedIn', letter: 'in', color: '#0a66c2' },
  nextRunAt: at(18),
  nextRunReason: 'blocked',
  blockedInARow: 2,
  blockedSearchPage: null,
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
    });
  });

  it('leaves out sources that are off or have no adapter', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });
    const unknown = source('unknown', { adapter: false, keywords: ['java'] });

    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, off, unknown], LIVE, NOON).title).toBe(
      'Collect from swissdevjobs, up to 21 requests?',
    );
  });

  it('names a resting source and does not count its requests', () => {
    expect(collectQuestion({ t: en, f: F }, [SWISSDEVJOBS, LINKEDIN_RESTING], LIVE, NOON)).toEqual({
      title: 'Collect from swissdevjobs, up to 21 requests?',
      text: 'LinkedIn is resting until 18:00 (blocked 2× in a row).',
      confirm: 'Collect',
    });
  });

  it('gives the day of a rest that ends on another day', () => {
    const tomorrow = sourceWith({ nextRunAt: at(9, 10, 17), nextRunReason: 'interval' });

    expect(collectQuestion({ t: en, f: F }, [tomorrow], LIVE, NOON).text).toBe(
      'jobsch is resting until 17 Nov 2026, 09:10.',
    );
  });

  it('counts a rest that is over as no rest', () => {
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
    });
  });

  it('asks for the one source picked, even one that is off', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });

    expect(
      collectQuestion({ t: en, f: F }, [JOBS_CH, off], { source: 'off', dryRun: false }, NOON)
        .title,
    ).toBe('Collect from off, up to 230 requests?');
  });

  it('says when no source would send a request', () => {
    expect(collectQuestion({ t: en, f: F }, [LINKEDIN_RESTING], LIVE, NOON)).toEqual({
      title: 'No source sends requests now',
      text: 'LinkedIn is resting until 18:00 (blocked 2× in a row).',
      confirm: 'Start anyway',
    });
    expect(collectQuestion({ t: en, f: F }, [], LIVE, NOON).text).toBe('No source is enabled.');
  });

  it('still asks when the sources could not be read', () => {
    expect(collectQuestion({ t: en, f: F }, null, LIVE, NOON)).toEqual({
      title: 'Collect from every enabled source?',
      text: 'The sources could not be read, so how many requests it sends is not known.',
      confirm: 'Collect',
    });
  });
});

describe('collectQuestion in Russian', () => {
  const RU = { t: ru, f: new Formats('ru') };

  it('counts sources and requests in the forms of their numbers', () => {
    expect(collectQuestion(RU, [JOBS_CH, SWISSDEVJOBS], LIVE, NOON)).toEqual({
      title: 'Собрать: 2 источника, не больше 341 запроса?',
      text: '',
      confirm: 'Собрать',
    });
  });

  it('names a resting source with the time it rests until', () => {
    expect(collectQuestion(RU, [SWISSDEVJOBS, LINKEDIN_RESTING], LIVE, NOON).text).toBe(
      'LinkedIn отдыхает до 18:00 (заблокирован 2× подряд).',
    );
  });
});
