import {
  dayLabel,
  duration,
  launchDays,
  launchProblems,
  markPairs,
  launchRow,
  sourceRows,
  SourceRow,
} from './launches';
import { en } from '../i18n/en';
import { Launch, Run } from '../api/run';
import { at, cardCheck, launch, pausedRun, refusal, run, source } from './test-data';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';
import { de } from '../i18n/de';

const F = new Formats('en-GB');
const WORDS = { w: en.collect, f: F, providers: en.settings.ai.providers };
const NOON = new Date(at(12));

const names = (source: string | null) =>
  ({ jobsch: 'jobs.ch', linkedin: 'LinkedIn' })[source ?? ''] ?? '—';

describe('launchRow', () => {
  it('says when, who and what came of a good start', () => {
    expect(launchRow(WORDS, launch(), names, NOON)).toEqual({
      id: 'l1',
      status: 'ok',
      statusText: 'Succeeded',
      title: '06:00, schedule',
      summary: '9 new',
      took: '4 min',
    });
  });

  it('counts only the new vacancies of a start with a blocked source', () => {
    const row = launchRow(
      WORDS,
      launch({
        trigger: 'manual',
        runs: [
          run(),
          run({
            id: 'r2',
            source: 'linkedin',
            marks: ['blocked'],
            counters: { ...run().counters, new: 2 },
          }),
        ],
      }),
      names,
      NOON,
    );

    expect(row.status).toBe('warn');
    expect(row.title).toBe('06:00, Collect now');
    expect(row.summary).toBe('11 new');
  });

  it('reads a throttled source as a problem status', () => {
    const row = launchRow(
      WORDS,
      launch({
        runs: [
          run(),
          run({
            id: 'r2',
            source: 'linkedin',
            marks: ['throttled'],
            counters: { ...run().counters, new: 2 },
            errors: ["LinkedIn search 'Java' page 0: HTTP 429"],
          }),
        ],
      }),
      names,
      NOON,
    );

    expect(row.status).toBe('warn');
    expect(row.statusText).toBe('Finished with a problem');
    expect(row.summary).toBe('11 new');
  });

  it('is failed when every run failed', () => {
    const row = launchRow(
      WORDS,
      launch({ status: 'failed', runs: [run({ status: 'failed', errors: ['timed out'] })] }),
      names,
      NOON,
    );

    expect(row.status).toBe('fail');
    expect(row.summary).toBe('9 new');
  });

  it('names the source that stopped when nothing came of a start', () => {
    const row = launchRow(
      WORDS,
      launch({
        runs: [
          run({ source: 'linkedin', marks: ['blocked'], counters: { ...run().counters, new: 0 } }),
        ],
      }),
      names,
      NOON,
    );

    expect(row.summary).toBe('LinkedIn blocked');
  });

  it('succeeds when the other sources were skipped and only the text limit was reached', () => {
    const row = launchRow(
      WORDS,
      launch({
        runs: [
          run({ marks: ['page_cap', 'limit'] }),
          run({
            id: 'r2',
            source: 'linkedin',
            status: 'failed',
            marks: ['skipped'],
            counters: { ...run().counters, new: 0 },
            errors: ["No adapter for source 'linkedin' yet, the source is skipped"],
          }),
        ],
      }),
      names,
      NOON,
    );

    expect(row.status).toBe('ok');
    expect(row.summary).toBe('9 new');
  });

  it('is skipped with the reason when no run sent a request', () => {
    const row = launchRow(
      WORDS,
      launch({
        runs: [
          run({ status: 'failed', marks: ['skipped'], errors: ['jobs.ch ran 12 minutes ago'] }),
        ],
      }),
      names,
      NOON,
    );

    expect(row.status).toBe('idle');
    expect(row.statusText).toBe('Skipped');
    expect(row.summary).toBe('jobs.ch ran 12 minutes ago');
  });

  it('is skipped with the pause of its source in words, to read in full', () => {
    const row = launchRow(WORDS, launch({ runs: [pausedRun()] }), names, NOON);

    expect(row.summary).toBe(
      'The last run of LinkedIn was less than 6 hours ago. It can start again from 18:00.',
    );
    expect(row.wraps).toBe(true);
  });

  it('counts what a dry run would add', () => {
    const row = launchRow(
      WORDS,
      launch({
        dryRun: true,
        runs: [run({ marks: ['budget', 'limit'], counters: { ...run().counters, closed: 2 } })],
      }),
      names,
      NOON,
    );

    expect(row.title).toBe('06:00, schedule, dry run');
    expect(row.status).toBe('warn');
    expect(row.summary).toBe('9 would be new');
  });

  it('is running until the last run ends', () => {
    const row = launchRow(WORDS, launch({ status: 'running', finishedAt: null }), names, NOON);

    expect(row.status).toBe('run');
    expect(row.took).toBe('running');
  });
});

describe('a start the user stopped', () => {
  const stopped = run({ marks: ['stopped'], counters: { ...run().counters, new: 0 } });
  const beforeItsFirstRequest = run({
    id: 'r2',
    marks: ['skipped', 'stopped'],
    counters: stopped.counters,
  });
  const nothing = launch({ runs: [stopped, beforeItsFirstRequest] });

  it('is neutral and says so', () => {
    const row = launchRow(WORDS, nothing, names, NOON);

    expect([row.status, row.statusText, row.summary]).toEqual([
      'idle',
      'Stopped by you',
      'Stopped by you',
    ]);
  });

  it('keeps what it found before the stop', () => {
    const found = launch({ runs: [run({ marks: ['stopped'] })] });

    expect(launchRow(WORDS, found, names, NOON).summary).toMatch(/^Stopped by you · \d+ new/);
  });

  it('says it for each source, also for one stopped before its first request', () => {
    const rows = sourceRows(en.collect, nothing, names);

    expect(rows.slice(0, 2).map((row) => [row.status, row.result])).toEqual([
      ['idle', 'Stopped by you'],
      ['idle', 'Stopped by you'],
    ]);
  });

  it('tells no problem about it', () => {
    const waiting = [source('jobsch', { textsWaiting: 153 })];

    expect(launchProblems(WORDS, nothing, names, NOON, waiting)).toEqual([]);
  });

  it('keeps the warning of a source that was blocked too', () => {
    const blocked = launch({ runs: [run({ marks: ['blocked', 'stopped'] })] });

    expect(launchRow(WORDS, blocked, names, NOON).status).toBe('warn');
    expect(launchProblems(WORDS, blocked, names, NOON, [])).toHaveLength(1);
  });
});

describe('launchDays', () => {
  it('groups the starts by their day', () => {
    const days = launchDays(
      WORDS,
      [
        launch({ launchId: 'a', startedAt: at(6) }),
        launch({ launchId: 'b', startedAt: at(18, 30, 15) }),
        launch({ launchId: 'c', startedAt: at(6, 0, 15) }),
        launch({ launchId: 'd', startedAt: at(6, 0, 13) }),
      ],
      names,
      new Date(at(12)),
    );

    expect(days.map((day) => [day.day, day.rows.map((row) => row.id)])).toEqual([
      ['Today', ['a']],
      ['Yesterday', ['b', 'c']],
      ['Friday 13 November', ['d']],
    ]);
  });
});

describe('dayLabel', () => {
  it('reads the day before midnight as yesterday', () => {
    expect(dayLabel(WORDS, new Date(at(23, 59, 15)), new Date(at(0, 1)))).toBe('Yesterday');
  });
});

describe('sourceRows', () => {
  it('gives each run its source name, status and result, and adds their total', () => {
    const rows = sourceRows(
      en.collect,
      launch({
        runs: [
          run(),
          run({ id: 'r2', source: 'linkedin', marks: ['blocked'] }),
          run({ id: 'r3', source: null, status: 'failed', marks: ['skipped'] }),
          run({ id: 'r4', source: 'linkedin', marks: ['throttled'] }),
        ],
      }),
      names,
    );

    expect(rows.map((row) => [row.source, row.status, row.result])).toEqual([
      ['jobs.ch', 'ok', 'ok'],
      ['LinkedIn', 'warn', 'stopped'],
      ['—', 'idle', 'skipped'],
      ['LinkedIn', 'warn', 'stopped'],
      ['Total', null, ''],
    ]);
    expect(rows[4]).toMatchObject({
      found: 1004,
      fresh: 36,
      titleRejected: 24,
      merged: 0,
      fetched: 12,
      requests: 68,
    });
  });

  const NOTHING_NEW = { ...run().counters, new: 0, titleRejected: 0, merged: 0, fetched: 0 };
  const NOTHING_AT_ALL = { ...NOTHING_NEW, found: 0, requests: 0 };
  const numbers = (row: SourceRow) => [
    row.found,
    row.fresh,
    row.titleRejected,
    row.merged,
    row.fetched,
    row.requests,
  ];

  it('shows the zeros of a finished run and has no total for one source', () => {
    const rows = sourceRows(en.collect, launch({ runs: [run({ counters: NOTHING_NEW })] }), names);

    expect(rows.map(numbers)).toEqual([[251, 0, 0, 0, 0, 17]]);
  });

  it('shows the zeros of finished and failed runs and of their total', () => {
    const rows = sourceRows(
      en.collect,
      launch({
        runs: [
          run({ counters: NOTHING_NEW }),
          run({ id: 'r2', source: 'linkedin', status: 'failed', counters: NOTHING_AT_ALL }),
        ],
      }),
      names,
    );

    expect(rows.map(numbers)).toEqual([
      [251, 0, 0, 0, 0, 17],
      [0, 0, 0, 0, 0, 0],
      [251, 0, 0, 0, 0, 17],
    ]);
  });

  it('leaves the zeros of a run that goes and of the total empty meanwhile', () => {
    const rows = sourceRows(
      en.collect,
      launch({
        runs: [
          run({ counters: NOTHING_NEW }),
          run({ id: 'r2', source: 'linkedin', status: 'running', counters: NOTHING_AT_ALL }),
        ],
      }),
      names,
    );

    expect(rows.map(numbers)).toEqual([
      [251, 0, 0, 0, 0, 17],
      ['', '', '', '', '', ''],
      [251, '', '', '', '', 17],
    ]);
  });

  it('leaves the row of a skipped source empty and counts zeros in the total', () => {
    const rows = sourceRows(
      en.collect,
      launch({
        runs: [
          run({ counters: NOTHING_NEW }),
          run({ id: 'r2', status: 'failed', marks: ['skipped'], counters: NOTHING_AT_ALL }),
        ],
      }),
      names,
    );

    expect(rows.map(numbers)).toEqual([
      [251, 0, 0, 0, 0, 17],
      ['', '', '', '', '', ''],
      [251, 0, 0, 0, 0, 17],
    ]);
  });

  it('counts the merged vacancies of each run and in the total', () => {
    const rows = sourceRows(
      en.collect,
      launch({
        runs: [
          run({ counters: { ...run().counters, merged: 2 } }),
          run({ id: 'r2', source: 'linkedin' }),
        ],
      }),
      names,
    );

    expect(rows.map((row) => row.merged)).toEqual([2, 0, 2]);
  });
});

describe('a search that brought nothing new', () => {
  const counters = (found: number, fresh = 0) => ({
    ...run().counters,
    found,
    new: fresh,
    titleRejected: fresh,
  });
  const known = (found: number, overrides: Partial<Run> = {}) =>
    run({ counters: counters(found), ...overrides });
  const said = (start: Launch) => ({
    list: launchRow(WORDS, start, names, NOON).summary,
    sources: sourceRows(en.collect, start, names).map((row) => row.known),
  });

  it('says so in the list and at the source', () => {
    expect(said(launch({ runs: [known(307)] }))).toEqual({
      list: 'all 307 already known',
      sources: ['all 307 already known'],
    });
  });

  it('says so for a dry run, which compares with what is stored too', () => {
    const start = launch({ dryRun: true, runs: [known(48, { dryRun: true })] });

    expect(said(start)).toEqual({
      list: 'all 48 already known',
      sources: ['all 48 already known'],
    });
  });

  it('says so at each source it holds for, and in the list only when it holds for the start', () => {
    const fresh = run({ id: 'r2', source: 'linkedin', counters: counters(20, 3) });

    expect(said(launch({ runs: [known(307), fresh] }))).toEqual({
      list: '3 new',
      sources: ['all 307 already known', '', ''],
    });
  });

  it('adds up what the sources of a start found for the list, not in their total', () => {
    const other = known(20, { id: 'r2', source: 'linkedin' });

    expect(said(launch({ runs: [known(307), other] }))).toEqual({
      list: 'all 327 already known',
      sources: ['all 307 already known', 'all 20 already known', ''],
    });
  });

  it.each<[string, Partial<Run>]>([
    ['found nothing', { counters: counters(0) }],
    ['found new cards the title rules filtered', { counters: counters(5, 5) }],
    ['was skipped', { status: 'failed', marks: ['skipped'] }],
    ['failed', { status: 'failed' }],
    ['was stopped by the user', { marks: ['stopped'] }],
    ['was blocked by the site', { marks: ['blocked'] }],
    ['was throttled by the site', { marks: ['throttled'] }],
    ['ran out of its requests', { marks: ['budget'] }],
  ])('does not say it of a run that %s', (_, overrides) => {
    const rows = sourceRows(en.collect, launch({ runs: [known(307, overrides)] }), names);

    expect(rows[0].known).toBe('');
    expect(
      launchRow(WORDS, launch({ runs: [known(307, overrides)] }), names, NOON).summary,
    ).not.toContain('already known');
  });

  it('does not say it while the run goes', () => {
    const going = known(307, { status: 'running', finishedAt: null });
    const start = launch({ status: 'running', finishedAt: null, runs: [going] });

    expect(said(start)).toEqual({ list: '0 new', sources: [''] });
  });

  it('keeps the trouble of another source in the list', () => {
    const blocked = run({
      id: 'r2',
      source: 'linkedin',
      marks: ['blocked'],
      counters: counters(0),
    });

    expect(said(launch({ runs: [known(307), blocked] }))).toEqual({
      list: 'LinkedIn blocked',
      sources: ['all 307 already known', '', ''],
    });
  });

  it.each([
    [1, '1 found, already known', '1 gefunden, schon bekannt', 'найдена 1, уже известна'],
    [2, 'all 2 already known', 'alle 2 schon bekannt', 'все 2 уже известны'],
    [5, 'all 5 already known', 'alle 5 schon bekannt', 'все 5 уже известны'],
    [11, 'all 11 already known', 'alle 11 schon bekannt', 'все 11 уже известны'],
    [21, 'all 21 already known', 'alle 21 schon bekannt', 'все уже известны: 21'],
  ])('words %i in each language', (found, english, german, russian) => {
    expect([en, de, ru].map((words) => words.collect.allKnown(found))).toEqual([
      english,
      german,
      russian,
    ]);
  });
});

describe('launchProblems', () => {
  it('says once what stopped a blocked source, with the code the site answered', () => {
    const blocked = run({
      source: 'linkedin',
      marks: ['blocked'],
      refusal: refusal(999),
    });

    expect(launchProblems(WORDS, launch({ runs: [run(), blocked] }), names, NOON, [])).toEqual([
      {
        status: 'warn',
        label: 'Blocked',
        text: 'LinkedIn stopped: the site blocked the search (code 999).',
        fix: 'Source settings',
        link: '/settings/sources',
      },
    ]);
  });

  it('offers to collect again after a failed run', () => {
    const failed = run({ status: 'failed', errors: ['search timed out three times'] });

    expect(launchProblems(WORDS, launch({ runs: [failed] }), names, NOON, [])).toEqual([
      {
        status: 'fail',
        text: 'jobs.ch failed (search timed out three times).',
        fix: 'Collect again',
        act: 'collect',
      },
    ]);
  });

  it('keeps a run whose card check failed successful and says why it stopped', () => {
    const checked = run({ cardCheck: cardCheck({ outcome: 'malformed_reply' }) });
    const start = launch({ runs: [checked] });

    expect(launchRow(WORDS, start, names, NOON).status).toBe('ok');
    expect(launchProblems(WORDS, start, names, NOON, [])).toEqual([
      {
        status: 'warn',
        text: 'jobs.ch: the card check stopped, the answer of the model could not be read.',
      },
    ]);
  });

  it('names what failed a run, not the card check that came before', () => {
    const failed = run({
      status: 'failed',
      errors: ['jobsch card check: Anthropic is not available', 'search timed out three times'],
      cardCheck: cardCheck({ outcome: 'provider_error' }),
    });

    const problems = launchProblems(WORDS, launch({ runs: [failed] }), names, NOON, []);

    expect(problems.map((problem) => problem.text)).toEqual([
      'jobs.ch failed (search timed out three times).',
      'jobs.ch: the card check stopped, the request to Anthropic failed (Anthropic is not available).',
    ]);
  });

  it('tells why a source did not run, without a button', () => {
    const skipped = run({ status: 'failed', marks: ['skipped'], errors: ['ran 12 minutes ago'] });

    expect(launchProblems(WORDS, launch({ runs: [skipped] }), names, NOON, [])).toEqual([
      { status: 'idle', label: 'Did not run', text: 'jobs.ch did not run (ran 12 minutes ago).' },
    ]);
  });

  it('tells the pause of a source in words, not the error of the server', () => {
    expect(launchProblems(WORDS, launch({ runs: [pausedRun()] }), names, NOON, [])).toEqual([
      {
        status: 'idle',
        label: 'Did not run',
        text: 'The last run of LinkedIn was less than 6 hours ago. It can start again from 18:00.',
      },
    ]);
  });

  const waiting = (textsWaiting: number) => [
    source('linkedin', { textsWaiting, limits: { ...source('linkedin').limits, textsPerRun: 15 } }),
  ];
  const limited = run({ source: 'linkedin', marks: ['limit', 'page_cap'] });

  it('tells how many texts wait when one run cannot load them, with the settings of the source', () => {
    expect(launchProblems(WORDS, launch({ runs: [limited] }), names, NOON, waiting(153))).toEqual([
      {
        status: 'info',
        label: 'Worth knowing',
        text: '153 LinkedIn vacancies wait for their text, 15 load per run. Raise the limit or narrow the search.',
        fix: 'Source settings',
        link: '/settings/sources',
        queryParams: { card: 'linkedin' },
      },
    ]);
  });

  it('notes no limit a run reached when the next run loads all that waits', () => {
    expect(launchProblems(WORDS, launch({ runs: [limited] }), names, NOON, waiting(15))).toEqual(
      [],
    );
  });

  it('says nothing about a run that went as it should', () => {
    expect(launchProblems(WORDS, launch(), names, NOON, [])).toEqual([]);
  });
});

describe('markPairs', () => {
  it('names a mark it does not know by its key', () => {
    expect(markPairs(en.shared.runMarks, ['new_mark'])).toEqual([
      { label: 'New mark', value: '', hint: 'new_mark' },
    ]);
  });
});

describe('duration', () => {
  it('counts seconds under a minute and minutes above', () => {
    expect(duration(en.collect, at(6), at(6))).toBe('0 s');
    expect(duration(en.collect, at(6), at(6, 2))).toBe('2 min');
  });
});

describe('launchRow in Russian', () => {
  it('says when, who and what came of a good start', () => {
    expect(
      launchRow(
        { w: ru.collect, f: new Formats('ru'), providers: ru.settings.ai.providers },
        launch(),
        names,
        NOON,
      ),
    ).toEqual({
      id: 'l1',
      status: 'ok',
      statusText: 'Успешно',
      title: '06:00, по расписанию',
      summary: 'новых: 9',
      took: '4 мин',
    });
  });
});
