import { source } from '../collect/test-data';
import { CATALOGS } from '../i18n/i18n-testing';
import {
  changesOf,
  isDirty,
  locationState,
  moveLocation,
  newLocation,
  reachOf,
  reachWords,
  rebaseSource,
  showLimit,
  SourceDraft,
  toDraft,
  toEdit,
  wordState,
} from './sources-draft';

const SAVED = source('linkedin', {
  enabled: false,
  keywords: ['Java', 'Spring Boot'],
  locations: [
    { query: 'Bern', placeId: null },
    { query: 'Zurich', placeId: 'place-zurich' },
  ],
  version: 4,
});

const WORDS = CATALOGS.en.settings.sources;

describe('sources draft', () => {
  it('starts as saved, with nothing to save', () => {
    const draft = toDraft(SAVED);

    expect(draft.keywords.map((item) => [item.value, wordState(item)])).toEqual([
      ['Java', ''],
      ['Spring Boot', ''],
    ]);
    expect(isDirty(draft)).toBe(false);
  });

  it('counts the switch and each limit as changed, words by their state', () => {
    const draft = toDraft(SAVED);
    const changed: SourceDraft = {
      ...draft,
      enabled: true,
      limits: { ...draft.limits, pagesPerQuery: 3 },
      keywords: [
        { ...draft.keywords[0], value: 'Kotlin' },
        { ...draft.keywords[1], removed: true },
        { id: -1, value: 'Staff Engineer', orig: null, removed: false },
      ],
    };

    expect(changesOf(changed)).toEqual({ changed: 3, added: 1, removed: 1 });
    expect(changed.keywords.map(wordState)).toEqual(['changed', 'removed', 'new']);
  });

  it('counts, saves and keeps over a newer version the switch of the card check', () => {
    const draft = { ...toDraft(SAVED), cardCheck: true };

    expect(changesOf(draft)).toEqual({ changed: 1, added: 0, removed: 0 });
    expect(toEdit(draft).cardCheck).toBe(true);
    expect(rebaseSource(draft, { ...SAVED, version: 5 }).cardCheck).toBe(true);
    expect(rebaseSource(toDraft(SAVED), { ...SAVED, cardCheck: true }).cardCheck).toBe(true);
  });

  it('counts each keyword in each location, and each keyword once without locations', () => {
    const draft = toDraft(SAVED);
    const reach = reachOf(draft);
    expect(reach).toEqual({ keywords: 2, locations: 2, searches: 4, pages: 120 });
    expect(reachWords(WORDS, reach)).toBe('4 searches a run (2 keywords × 2 locations)');

    const noPlace = reachOf({ ...draft, locations: [] });
    expect(noPlace.searches).toBe(2);
    expect(reachWords(WORDS, noPlace)).toBe('2 searches a run (2 keywords, no location)');
    expect(
      reachWords(WORDS, reachOf({ ...draft, keywords: draft.keywords.slice(1), locations: [] })),
    ).toBe('1 search a run (1 keyword, no location)');
  });

  it('saves the kept words trimmed, without removed or blank ones, with the version read', () => {
    const draft = toDraft(SAVED);

    expect(
      toEdit({
        ...draft,
        keywords: [
          { ...draft.keywords[0], value: ' Kotlin ' },
          { ...draft.keywords[1], removed: true },
          { id: -2, value: '  ', orig: null, removed: false },
        ],
      }),
    ).toEqual({
      enabled: false,
      cardCheck: false,
      keywords: ['Kotlin'],
      locations: [
        { query: 'Bern', placeId: null },
        { query: 'Zurich', placeId: 'place-zurich' },
      ],
      limits: SAVED.limits,
      version: 4,
    });
  });

  it('sends a place just chosen without a query, for the server to name it', () => {
    const draft = toDraft(SAVED);

    const edit = toEdit({
      ...draft,
      locations: [moveLocation(draft.locations[0], 'place-bern'), newLocation('place-ch')],
    });

    expect(edit.locations).toEqual([{ placeId: 'place-bern' }, { placeId: 'place-ch' }]);
  });

  it('marks a location changed by its place, and back to its place as it was saved', () => {
    const draft = toDraft(SAVED);
    const moved = moveLocation(draft.locations[1], 'place-bern');

    const states = [
      locationState(moved),
      locationState(moveLocation(moved, 'place-zurich')),
      locationState(newLocation('place-ch')),
      locationState({ ...draft.locations[0], removed: true }),
    ];

    expect(states).toEqual(['changed', '', 'new', 'removed']);
    expect(moveLocation(moved, 'place-zurich').query).toBe('Zurich');
  });

  it('counts a removed location as removed and a new one as added', () => {
    const draft = toDraft(SAVED);

    const changes = changesOf({
      ...draft,
      locations: [
        { ...draft.locations[0], removed: true },
        draft.locations[1],
        newLocation('place-ch'),
      ],
    });

    expect(changes).toEqual({ changed: 0, added: 1, removed: 1 });
  });

  it('reads limits as people say them', () => {
    expect(showLimit(WORDS, 'pauseMs', 2000)).toBe('2 s');
    expect(showLimit(WORDS, 'minIntervalMinutes', 360)).toBe('6 h');
    expect(showLimit(WORDS, 'minIntervalMinutes', 45)).toBe('45 min');
    expect(showLimit(WORDS, 'minIntervalMinutes', 0)).toBe('off');
  });
});
