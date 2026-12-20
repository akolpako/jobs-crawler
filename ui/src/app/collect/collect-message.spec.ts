import { collectMessage } from './collect-message';
import { at, pause, pausedRun, run } from './test-data';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';

const WORDS = { t: en, f: new Formats('en-GB') };
const NOON = new Date(at(12));
const names = (source: string | null) =>
  ({ jobsch: 'jobs.ch', linkedin: 'LinkedIn' })[source ?? ''] ?? '—';

describe('collectMessage', () => {
  it('counts the runs when all of them started', () => {
    expect(collectMessage(WORDS, [run({ status: 'running' })], names, NOON)).toEqual({
      kind: 'ok',
      text: 'Collection started: 1 run.',
      skipped: [],
    });
  });

  it('says that nothing was started, why, and what a start anyway would start', () => {
    expect(collectMessage(WORDS, [pausedRun({ dryRun: true })], names, NOON)).toEqual({
      kind: 'warn',
      text: 'Nothing was started.',
      skipped: [
        {
          runId: 'r1',
          text: 'The last run of LinkedIn was less than 6 hours ago. It can start again from 18:00.',
          again: { source: 'linkedin', name: 'LinkedIn', dryRun: true },
        },
      ],
    });
  });

  it('says both when some sources started and some did not', () => {
    const blocked = pausedRun({ id: 'r2', pause: pause({ reason: 'blocked', blockedInARow: 2 }) });

    const message = collectMessage(WORDS, [run({ status: 'running' }), blocked], names, NOON);

    expect(message.text).toBe('Collection started: 1 run, skipped: 1.');
    expect(message.skipped.map((skip) => skip.text)).toEqual([
      'LinkedIn is paused until 18:00: the site blocked requests.',
    ]);
  });

  it.each([
    ['its budget', { marks: ['budget', 'skipped'] }, en.shared.runMarks.hints.budget],
    ['nothing to request', { marks: ['skipped'] }, 'There was nothing to request.'],
    ['another refusal', { marks: ['skipped'], errors: ['No adapter'] }, 'No adapter'],
  ] as const)('offers no start anyway of a source skipped for %s', (_, overrides, reason) => {
    expect(collectMessage(WORDS, [run(overrides)], names, NOON).skipped).toEqual([
      { runId: 'r1', text: `jobs.ch: ${reason}`, again: null },
    ]);
  });
});
