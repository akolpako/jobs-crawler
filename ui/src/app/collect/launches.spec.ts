import {
  dayLabel,
  duration,
  launchDays,
  launchErrors,
  launchMarks,
  markPairs,
  launchRow,
  sourceRows,
} from './launches';
import { en } from '../i18n/en';
import { at, launch, run } from './test-data';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';

const F = new Formats('en-GB');
const WORDS = { w: en.collect, f: F };

const names = (source: string | null) =>
  ({ jobsch: 'jobs.ch', linkedin: 'LinkedIn' })[source ?? ''] ?? '—';

describe('launchRow', () => {
  it('says when, who and what came of a good start', () => {
    expect(launchRow(WORDS, launch(), names)).toEqual({
      id: 'l1',
      status: 'ok',
      statusText: 'Succeeded',
      title: '06:00, schedule',
      summary: '9 new',
      took: '4 min',
    });
  });

  it('names a blocked source and a problem status', () => {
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
    );

    expect(row.status).toBe('warn');
    expect(row.title).toBe('06:00, Collect now');
    expect(row.summary).toBe('11 new, LinkedIn blocked');
  });

  it('names a throttled source and a problem status', () => {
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
    );

    expect(row.status).toBe('warn');
    expect(row.statusText).toBe('Finished with a problem');
    expect(row.summary).toBe('11 new, LinkedIn stopped by the site check');
  });

  it('is failed when every run failed', () => {
    const row = launchRow(
      WORDS,
      launch({ status: 'failed', runs: [run({ status: 'failed', errors: ['timed out'] })] }),
      names,
    );

    expect(row.status).toBe('fail');
    expect(row.summary).toBe('9 new, jobs.ch failed');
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
    );

    expect(row.status).toBe('ok');
    expect(row.summary).toBe('9 new, text limit reached');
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
    );

    expect(row.status).toBe('idle');
    expect(row.statusText).toBe('Skipped');
    expect(row.summary).toBe('skipped: jobs.ch ran 12 minutes ago');
  });

  it('counts what a dry run would add and the budget, limit and taken down', () => {
    const row = launchRow(
      WORDS,
      launch({
        dryRun: true,
        runs: [run({ marks: ['budget', 'limit'], counters: { ...run().counters, closed: 2 } })],
      }),
      names,
    );

    expect(row.title).toBe('06:00, schedule, dry run');
    expect(row.status).toBe('warn');
    expect(row.summary).toBe(
      'nothing saved, 9 would be new, jobs.ch out of budget, text limit reached, 2 taken down',
    );
  });

  it('is running until the last run ends', () => {
    const row = launchRow(WORDS, launch({ status: 'running', finishedAt: null }), names);

    expect(row.status).toBe('run');
    expect(row.took).toBe('running');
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
  it('gives each run its source name, status and result', () => {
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
    ]);
    expect(rows[0]).toMatchObject({
      found: 251,
      fresh: 9,
      titleRejected: 6,
      fetched: 3,
      requests: 17,
    });
  });
});

describe('launchMarks and launchErrors', () => {
  it('lists each mark once with its meaning and each error with its source', () => {
    const value = launch({
      runs: [
        run({ marks: ['limit'] }),
        run({ id: 'r2', source: 'linkedin', marks: ['limit'], errors: ['999'] }),
      ],
    });

    expect(launchMarks(en.shared.runMarks, value)).toEqual([
      {
        label: 'Text budget ran out',
        value: 'The text budget of the run ran out; the next run fetches the rest.',
        hint: 'limit',
      },
    ]);
    expect(launchErrors(value, names)).toEqual(['LinkedIn: 999']);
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
    expect(launchRow({ w: ru.collect, f: new Formats('ru') }, launch(), names)).toEqual({
      id: 'l1',
      status: 'ok',
      statusText: 'Успешно',
      title: '06:00, по расписанию',
      summary: 'новых: 9',
      took: '4 мин',
    });
  });
});
