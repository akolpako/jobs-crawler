import { spelling, TOWNS_READY, TREE, waiting } from '../api/place-testing';
import { CATALOGS, formatsIn } from '../i18n/i18n-testing';
import {
  countryGroups,
  deleteQuestion,
  duplicatePairs,
  holdsWords,
  keepingMarked,
  lineOf,
  mergeTargets,
  moveTargets,
  noPlaceRows,
  placeLines,
  townsLine,
  unrecognisedRows,
} from './places-view';

const DAY = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });
const FREE = { vacancies: false, spellings: false, places: false, sources: [] };
const WORDS = { w: CATALOGS.en.settings.places, formats: formatsIn('en') };

describe('placeLines', () => {
  const lines = placeLines(WORDS, TREE);
  const line = (id: string) => lines.find((it) => it.id === id)!;

  it('shows a region and the city of its name as one line with the code of the region', () => {
    expect(lines.map((it) => [it.place.name, it.kind, it.what, it.code])).toEqual([
      ['Switzerland', 'country', 'country', 'CH'],
      ['Vaud', 'region', 'region', 'CH-VD'],
      ['Zürich', 'city and region', 'city and region', 'CH-ZH'],
      ['Winterthur', 'city', 'city · Zürich', null],
      ['Zug', 'city and region', 'city and region', 'CH-ZG'],
      ['Cham', 'city', 'city · Zug', null],
      ['Lausanne', 'city', 'city · Vaud', null],
      ['Cham', 'city', 'city', null],
      ['Bern', 'city', 'city', null],
      ['Oerlikon', 'district', 'district · Zürich', null],
    ]);
  });

  it('keeps the city as the place of a shared line and the region next to it', () => {
    expect([line('zurich').place.id, line('zurich').region?.id, line('vd').region]).toEqual([
      'zurich',
      'zh',
      null,
    ]);
  });

  it('knows the country of every line', () => {
    expect(new Set(lines.map((it) => it.countryId))).toEqual(new Set(['ch']));
  });

  it('says what a place stands in, from the nearest up', () => {
    expect([line('ch').path, line('zurich').path, line('oerlikon').path]).toEqual([
      '',
      'ZH · CH',
      'Zürich · ZH · CH',
    ]);
  });

  it('lists the spellings with who marked them and the other places of a shared one', () => {
    expect(line('zurich').spellings.map((it) => [it.raw, it.note, it.marked])).toEqual([
      ['Zürich', '', `agent, ${DAY.format(new Date('2026-11-15T08:00:00Z'))}`],
      ['8005 Zürich', '', `you, ${DAY.format(new Date('2026-11-20T08:00:00Z'))}`],
      [
        'Bern, Luzern und Zürich',
        'with Bern and Lausanne',
        `agent, ${DAY.format(new Date('2026-11-15T08:00:00Z'))}`,
      ],
    ]);
  });

  it('says what holds a place, nothing for a free one, and the towns of a country', () => {
    expect([line('ch').holds, line('winterthur').holds, line('ch').towns?.action]).toEqual([
      'cannot be deleted: it has places in it and is used by a location of LinkedIn',
      '',
      'Update',
    ]);
  });
});

describe('holdsWords', () => {
  it('names what holds a place in words', () => {
    expect([
      holdsWords(WORDS, { vacancies: true, spellings: true, places: true, sources: ['LinkedIn'] }),
      holdsWords(WORDS, { ...FREE, sources: ['LinkedIn', 'jobs.ch'] }),
      holdsWords(WORDS, FREE),
    ]).toEqual([
      'cannot be deleted: it has vacancies, spellings and places in it and is used by a location of LinkedIn',
      'is used by a location of LinkedIn and jobs.ch',
      '',
    ]);
  });
});

describe('townsLine', () => {
  it('says a country without a file as a normal state and offers Download', () => {
    expect(townsLine(WORDS, null, 'Germany')).toEqual({
      icon: 'idle',
      text: 'Its towns are not downloaded. Only its larger cities are found.',
      title: '',
      action: 'Download',
    });
  });

  it('says a file downloaded with its count and day, and offers Update', () => {
    expect(townsLine(WORDS, TOWNS_READY, 'Switzerland')).toEqual({
      icon: 'ok',
      text: '13 200 towns',
      title: `13 200 towns of Switzerland are known, downloaded ${DAY.format(new Date('2026-11-19T08:00:00Z'))}`,
      action: 'Update',
    });
  });

  it('says a file is downloading, with no action', () => {
    expect(
      townsLine(WORDS, { ...TOWNS_READY, state: 'loading', count: null }, 'Switzerland'),
    ).toEqual({
      icon: 'run',
      text: 'Downloading its towns… Until then only its larger cities are found.',
      title: '',
      action: null,
    });
  });

  it('says why a file failed and offers Retry', () => {
    const failed = {
      state: 'failed' as const,
      at: '2026-11-24T09:12:00Z',
      count: null,
      reason: 'download.geonames.org did not answer',
    };

    expect(townsLine(WORDS, failed, 'Germany')).toMatchObject({
      icon: 'fail',
      text: 'Its towns were not downloaded: download.geonames.org did not answer. Only its larger cities are found.',
      action: 'Retry',
    });
  });
});

describe('countryGroups', () => {
  const lines = placeLines(WORDS, TREE);
  const found = (search: string) =>
    countryGroups(lines, search).map((group) => [
      group.country.place.name,
      group.lines.map((line) => line.place.name),
    ]);

  it('lists the places of a country flat, by name', () => {
    expect(found('')).toEqual([
      [
        'Switzerland',
        ['Bern', 'Cham', 'Cham', 'Lausanne', 'Oerlikon', 'Vaud', 'Winterthur', 'Zug', 'Zürich'],
      ],
    ]);
  });

  it('keeps the lines found by name, code or spelling with their country', () => {
    expect([found('winter'), found('canton de'), found('ch-zg')]).toEqual([
      [['Switzerland', ['Winterthur']]],
      [['Switzerland', ['Vaud']]],
      [['Switzerland', ['Zug']]],
    ]);
  });

  it('finds nothing for a text no place has', () => {
    expect(found('Paris')).toEqual([]);
  });
});

describe('lineOf', () => {
  const lines = placeLines(WORDS, TREE);

  it('finds the line of a place and the shared line of a region', () => {
    expect([lineOf(lines, 'cham2')?.id, lineOf(lines, 'zh')?.id]).toEqual(['cham2', 'zurich']);
  });

  it('finds none without an id or for an unknown one', () => {
    expect([lineOf(lines, undefined), lineOf(lines, 'gone')]).toEqual([null, null]);
  });
});

describe('deleteQuestion', () => {
  const lines = placeLines(WORDS, TREE);

  it('says what stays above a place', () => {
    expect(deleteQuestion(WORDS, lineOf(lines, 'winterthur')!, TREE)).toEqual({
      title: 'Delete Winterthur?',
      text: 'Winterthur has no vacancies, no spellings and no places in it. Zürich and Switzerland stay. This cannot be taken back.',
    });
  });

  it('says that a city and its region go together', () => {
    expect(deleteQuestion(WORDS, lineOf(lines, 'zug')!, TREE).text).toBe(
      'Zug has no vacancies, no spellings and no places in it. The city and its region (CH-ZG) go together. Switzerland stays. This cannot be taken back.',
    );
  });

  it('says that a country takes the file of its towns', () => {
    expect(deleteQuestion(WORDS, lineOf(lines, 'ch')!, TREE).text).toBe(
      'Switzerland has no vacancies, no spellings and no places in it. The towns downloaded for it go with it. This cannot be taken back.',
    );
  });

  it('says nothing of towns for a country without a file', () => {
    const townless = TREE.map((entry) => ({ ...entry, towns: null }));

    expect(deleteQuestion(WORDS, lineOf(lines, 'ch')!, townless).text).toBe(
      'Switzerland has no vacancies, no spellings and no places in it. This cannot be taken back.',
    );
  });
});

describe('duplicatePairs', () => {
  it('pairs a place with the older one it looks like, each with what it stands in', () => {
    const pairs = duplicatePairs(WORDS.w, TREE);

    expect(
      pairs.map((pair) => [
        pair.fresh.place.id,
        pair.freshWords,
        pair.old.place.id,
        pair.oldWords,
        pair.oldName,
      ]),
    ).toEqual([['cham2', 'in Switzerland', 'cham', 'in Zug', 'Cham, Zug']]);
  });

  it('leaves out a place that looks like one no longer stored', () => {
    expect(
      duplicatePairs(
        WORDS.w,
        TREE.filter((entry) => entry.place.id !== 'cham'),
      ),
    ).toEqual([]);
  });
});

describe('noPlaceRows', () => {
  it.each([
    ['en', '12 vacancies', '1 vacancy'],
    ['de', '12 Stellen', '1 Stelle'],
    ['ru', '12 вакансий', '1 вакансия'],
  ] as const)('counts the vacancies of a spelling: %s', (language, many, one) => {
    const rows = noPlaceRows(CATALOGS[language].settings.places, [
      waiting('Opportunity', 12, 'no_place'),
      waiting('Nice', 1, 'no_place'),
    ]);

    expect(rows.map((row) => [row.raw, row.vacancies])).toEqual([
      ['Opportunity', many],
      ['Nice', one],
    ]);
  });

  it('gives the example of a spelling, and none without vacancies', () => {
    const rows = noPlaceRows(WORDS.w, [
      waiting('Opportunity', 1, 'no_place'),
      waiting('Nice', 0, 'no_place'),
    ]);

    expect(rows.map((row) => row.example)).toEqual([
      'For example: Senior Java Consultant, Tannwald IT Services AG',
      '',
    ]);
  });
});

describe('unrecognisedRows', () => {
  it('shows a spelling with an example, not set', () => {
    expect(unrecognisedRows(WORDS.w, [waiting('Buchs', 1, 'ambiguous')], {}, TREE)).toEqual([
      {
        key: 'buchs',
        raw: 'Buchs',
        example: 'For example: Senior Java Consultant, Tannwald IT Services AG',
        places: [],
        placeIds: [],
        remote: false,
        reason: '',
      },
    ]);
  });

  it.each([
    ['en', 'you removed its marking'],
    ['ru', 'вы сняли отметку'],
    ['de', 'Zuordnung von Ihnen entfernt'],
  ] as const)('says why a spelling the user took off is listed: %s', (language, reason) => {
    const takenOff = {
      ...waiting('Buchs', 1),
      spelling: spelling('Buchs', [], { state: 'pending', by: 'user' }),
    };

    const [row] = unrecognisedRows(CATALOGS[language].settings.places, [takenOff], {}, TREE);

    expect([row.reason, row.places]).toEqual([reason, []]);
  });

  it('drops the reason once the taken-off spelling is set', () => {
    const takenOff = {
      ...waiting('Buchs', 1),
      spelling: spelling('Buchs', [], { state: 'pending', by: 'user' }),
    };
    const marked = { buchs: spelling('Buchs', ['zurich'], { by: 'user' }) };

    expect(unrecognisedRows(WORDS.w, [takenOff], marked, TREE)[0].reason).toBe('');
  });

  it('shows no example for a spelling without vacancies', () => {
    expect(unrecognisedRows(WORDS.w, [waiting('Nowhere', 0)], {}, TREE)[0].example).toBe('');
  });

  it('keeps a spelling marked in this visit with the names of its places', () => {
    const marked = { buchs: spelling('Buchs', ['zurich', 'winterthur'], { by: 'user' }) };

    expect(unrecognisedRows(WORDS.w, [waiting('Buchs', 1)], marked, TREE)[0]).toMatchObject({
      places: ['Zürich', 'Winterthur'],
      placeIds: ['zurich', 'winterthur'],
      remote: false,
    });
  });

  it('shows a spelling marked as remote work', () => {
    const marked = { buchs: spelling('Buchs', [], { state: 'remote' }) };

    expect(unrecognisedRows(WORDS.w, [waiting('Buchs', 1)], marked, TREE)[0]).toMatchObject({
      places: ['Remote'],
      placeIds: [],
      remote: true,
    });
  });
});

describe('keepingMarked', () => {
  const keys = (list: readonly { spelling: { key: string } }[]) =>
    list.map((it) => it.spelling.key);
  const marked = { buchs: spelling('Buchs', ['zurich'], { by: 'user' }) };

  it('keeps the rows where they are, the marked ones too, and puts new ones last', () => {
    const before = [waiting('Zug', 1), waiting('Buchs', 1), waiting('Cham', 1)];

    expect(keys(keepingMarked([waiting('Aarau', 1), waiting('Zug', 1)], before, marked))).toEqual([
      'zug',
      'buchs',
      'aarau',
    ]);
  });

  it('takes the fresh counts of a spelling the new read still has', () => {
    const list = keepingMarked([waiting('Buchs', 2)], [waiting('Buchs', 1)], marked);

    expect(list.map((it) => it.vacancies)).toEqual([2]);
  });
});

describe('the server as a maker', () => {
  const byServer = TREE.map((entry) => ({
    ...entry,
    place: { ...entry.place, by: 'system' as const },
    spellings: entry.spellings.map((it) => ({ ...it, by: 'system' as const })),
  }));
  const day = (language: 'en' | 'ru' | 'de') =>
    formatsIn(language).dayMonth('2026-11-15T08:00:00Z');

  it.each([
    ['en', 'server, ', 'created by the server on '],
    ['ru', 'сервер, ', 'создано: сервер, '],
    ['de', 'Server, ', 'angelegt vom Server am '],
  ] as const)('is named in the interface language: %s', (language, marked, created) => {
    const words = { w: CATALOGS[language].settings.places, formats: formatsIn(language) };

    const lines = placeLines(words, byServer);
    const zug = lines.find((it) => it.id === 'zug')!;

    expect(zug.spellings[0].marked).toBe(`${marked}${day(language)}`);
    expect(zug.created.startsWith(created)).toBe(true);
    expect(
      JSON.stringify(lines.map((it) => [it.created, it.spellings.map((s) => s.marked)])),
    ).not.toContain('system');
  });
});

describe('moveTargets', () => {
  const lines = placeLines(WORDS, TREE);
  const targets = (id: string) =>
    moveTargets(lineOf(lines, id)!, TREE).map((option) => option.name);

  it('offers a city the countries and the regions but the one it is in', () => {
    expect(targets('cham2')).toEqual(['Vaud', 'Zug', 'Zürich']);
    expect(targets('cham')).toEqual(['Switzerland', 'Vaud', 'Zürich']);
  });

  it('offers a district the cities but its own', () => {
    expect(targets('oerlikon')).toEqual(['Bern', 'Cham', 'Cham', 'Lausanne', 'Winterthur', 'Zug']);
  });
});

describe('mergeTargets', () => {
  const lines = placeLines(WORDS, TREE);

  it('offers the other places of the same kind, the parent named where names are shared', () => {
    const targets = mergeTargets(lineOf(lines, 'cham2')!, TREE);

    expect(targets.map((option) => [option.name, option.hint])).toEqual([
      ['Bern', null],
      ['Cham', null],
      ['Lausanne', null],
      ['Winterthur', null],
      ['Zug', null],
      ['Zürich', null],
    ]);
  });

  it('offers a region the other regions, also one shown as its city', () => {
    expect(mergeTargets(lineOf(lines, 'vd')!, TREE).map((option) => option.name)).toEqual([
      'Zug',
      'Zürich',
    ]);
  });
});
