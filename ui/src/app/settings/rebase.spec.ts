import { source } from '../collect/test-data';
import { rebaseDraft, toDraft as aiDraft } from './ai/ai-draft';
import { SETTINGS as MODELS } from './ai/ai-testing';
import { rebaseWords } from './rebase';
import { rebaseSchedule } from './schedule-page';
import { liveLocations, liveWords, rebaseSource, toDraft } from './sources-draft';

describe('rebaseWords', () => {
  it('removes what the user removed and adds what the user added to the stored words', () => {
    expect(rebaseWords(['a', 'b'], ['a', 'c'], ['a', 'b', 'd'])).toEqual(['a', 'd', 'c']);
  });

  it('adds a word both added once', () => {
    expect(rebaseWords(['a'], ['a', 'c'], ['a', 'c'])).toEqual(['a', 'c']);
  });
});

describe('rebaseSource', () => {
  const ZURICH = { query: 'Zurich', placeId: 'zurich' };
  const BASEL = { query: 'Basel', placeId: 'basel' };
  const WAS = source('jobsch', { keywords: ['java', 'spring'], locations: [ZURICH], version: 1 });
  const NOW = source('jobsch', {
    keywords: ['java', 'spring', 'quarkus'],
    locations: [ZURICH, BASEL],
    limits: { ...WAS.limits, pagesPerQuery: 9 },
    version: 2,
  });

  it('is the stored source when the user changed nothing', () => {
    expect(rebaseSource(toDraft(WAS), NOW).limits.pagesPerQuery).toBe(9);
    expect(liveWords(rebaseSource(toDraft(WAS), NOW).keywords)).toEqual(NOW.keywords);
  });

  it('keeps a removal, a move and a changed limit', () => {
    const draft = toDraft(WAS);
    const mine = {
      ...draft,
      keywords: [{ ...draft.keywords[0], removed: true }, draft.keywords[1]],
      locations: [{ ...draft.locations[0], placeId: 'bern', query: null }],
      limits: { ...draft.limits, pauseMs: 5 },
    };

    const rebased = rebaseSource(mine, NOW);

    expect(liveWords(rebased.keywords)).toEqual(['spring', 'quarkus']);
    expect(liveLocations(rebased.locations)).toEqual([{ placeId: 'bern' }, BASEL]);
    expect([rebased.limits.pauseMs, rebased.limits.pagesPerQuery]).toEqual([5, 9]);
    expect(rebased.saved).toBe(NOW);
  });
});

describe('rebaseSchedule', () => {
  const WAS = { enabled: false, cron: '0 0 6 * * *', zone: 'Europe/Zurich' };
  const MINE = {
    enabled: true,
    kind: 'daily',
    at: '06:00',
    every: '6',
    cron: WAS.cron,
    zone: WAS.zone,
  } as const;

  it('takes the stored time when the user left it alone', () => {
    const now = { ...WAS, cron: '0 0 9 * * *' };

    expect(rebaseSchedule(WAS, MINE, now)).toEqual(
      expect.objectContaining({ enabled: true, at: '09:00' }),
    );
  });
});

describe('rebaseDraft of AI', () => {
  it('keeps the chosen models and takes the stored switches and limits', () => {
    const now = {
      ...MODELS,
      tier: 'quality' as const,
      limits: { ...MODELS.limits, costUsd: 7 },
    };

    const rebased = rebaseDraft(MODELS, { ...aiDraft(MODELS), tier: 'economy' }, now);

    expect([rebased.tier, rebased.cost]).toEqual(['economy', 7]);
  });
});
