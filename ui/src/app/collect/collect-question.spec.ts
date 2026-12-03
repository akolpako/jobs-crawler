import { SourceConfig } from '../api/source';
import { collectQuestion } from './collect-question';
import { at, source } from './test-data';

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
});

function sourceWith(overrides: Partial<SourceConfig>): SourceConfig {
  return source('jobsch', { keywords: ['java'], ...overrides });
}

describe('collectQuestion', () => {
  it('counts every enabled source and the pages, texts and checks each may request', () => {
    expect(collectQuestion([JOBS_CH, SWISSDEVJOBS], LIVE, NOON)).toEqual({
      title: 'Collect from 2 sources, up to 341 requests?',
      text: '',
      confirm: 'Collect',
    });
  });

  it('leaves out sources that are off or have no adapter', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });
    const unknown = source('unknown', { adapter: false, keywords: ['java'] });

    expect(collectQuestion([SWISSDEVJOBS, off, unknown], LIVE, NOON).title).toBe(
      'Collect from swissdevjobs, up to 21 requests?',
    );
  });

  it('names a resting source and does not count its requests', () => {
    expect(collectQuestion([SWISSDEVJOBS, LINKEDIN_RESTING], LIVE, NOON)).toEqual({
      title: 'Collect from swissdevjobs, up to 21 requests?',
      text: 'LinkedIn is resting until 18:00 (blocked 2× in a row).',
      confirm: 'Collect',
    });
  });

  it('gives the day of a rest that ends on another day', () => {
    const tomorrow = sourceWith({ nextRunAt: at(9, 10, 17), nextRunReason: 'interval' });

    expect(collectQuestion([tomorrow], LIVE, NOON).text).toBe(
      'jobsch is resting until 17 Nov 2026, 09:10.',
    );
  });

  it('counts a rest that is over as no rest', () => {
    const rested = sourceWith({ nextRunAt: at(11), nextRunReason: 'interval' });

    expect(collectQuestion([rested], LIVE, NOON).title).toBe(
      'Collect from jobsch, up to 230 requests?',
    );
  });

  it('counts no more than the budget left today', () => {
    const nearlySpent = sourceWith({ requestsToday: 390 });

    expect(collectQuestion([nearlySpent], LIVE, NOON).title).toBe(
      'Collect from jobsch, up to 10 requests?',
    );
  });

  it('names a source with its budget spent', () => {
    const spent = sourceWith({ requestsToday: 400 });

    expect(collectQuestion([SWISSDEVJOBS, spent], LIVE, NOON).text).toBe(
      'jobsch has no requests left today.',
    );
  });

  it('asks a dry run for the pages of its searches only', () => {
    expect(collectQuestion([JOBS_CH], { source: null, dryRun: true }, NOON)).toEqual({
      title: 'Search jobs.ch without saving, up to 120 requests?',
      text: '',
      confirm: 'Search',
    });
  });

  it('asks for the one source picked, even one that is off', () => {
    const off = source('off', { enabled: false, keywords: ['java'] });

    expect(collectQuestion([JOBS_CH, off], { source: 'off', dryRun: false }, NOON).title).toBe(
      'Collect from off, up to 230 requests?',
    );
  });

  it('says when no source would send a request', () => {
    expect(collectQuestion([LINKEDIN_RESTING], LIVE, NOON)).toEqual({
      title: 'No source sends requests now',
      text: 'LinkedIn is resting until 18:00 (blocked 2× in a row).',
      confirm: 'Start anyway',
    });
    expect(collectQuestion([], LIVE, NOON).text).toBe('No source is enabled.');
  });

  it('still asks when the sources could not be read', () => {
    expect(collectQuestion(null, LIVE, NOON)).toEqual({
      title: 'Collect from every enabled source?',
      text: 'The sources could not be read, so how many requests it sends is not known.',
      confirm: 'Collect',
    });
  });
});
