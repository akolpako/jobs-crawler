import {
  ago,
  appliedDay,
  appliedMetrics,
  emptyText,
  lastActivity,
  reminderPill,
} from './applied-view';
import { application, applicationPage } from './test-data';
import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { ru } from '../i18n/ru';

const F = new Formats('en-GB');

const TODAY = '2026-12-01';

describe('Applied view', () => {
  it.each([
    ['2026-11-06', '6 Nov'],
    ['2025-12-30', '30 Dec 2025'],
  ])('reads the day %s as %s', (iso, said) => {
    expect(appliedDay(F, iso, TODAY)).toBe(said);
  });

  it.each([
    ['2026-12-01', 'today'],
    ['2026-11-30', 'yesterday'],
    ['2026-11-06', '25 days ago'],
  ])('says %s was %s', (iso, said) => {
    expect(ago(en.applied, iso, TODAY)).toBe(said);
  });

  it.each([
    [application(), { what: 'Sent', when: '6 Nov · 25 days quiet' }],
    [
      application({
        events: [{ at: '2026-11-30', status: 'interview', note: null }],
        quietDays: 1,
      }),
      { what: 'Interview', when: '30 Nov · 1 day quiet' },
    ],
    [
      application({
        status: 'rejected',
        events: [{ at: '2026-11-20', status: 'rejected', note: 'After the round.' }],
        quietDays: null,
      }),
      { what: 'After the round.', when: '20 Nov' },
    ],
    [application({ quietDays: 0, appliedAt: TODAY }), { what: 'Sent', when: '1 Dec' }],
  ])('tells the last activity of %o', (app, said) => {
    expect(lastActivity({ w: en.applied, f: F }, app, TODAY)).toEqual(said);
  });

  it.each([
    ['follow_up', 'Follow up'],
    ['no_answer', 'No answer'],
  ] as const)('tags the reminder %s', (reminder, text) => {
    expect(reminderPill(en.applied, application({ reminder }))).toEqual({ text, tone: 'violet' });
  });

  it('tags nothing without a reminder', () => {
    expect(reminderPill(en.applied, application())).toBeNull();
  });

  it('counts the metrics from the answer', () => {
    expect(appliedMetrics(en.applied, F, applicationPage([]))).toEqual([
      { label: 'Sent', value: 10, context: '1 this month' },
      { label: 'Waiting for an answer', value: 4 },
      { label: 'Interviews', value: 1, context: 'and 1 offer' },
      { label: 'Closed', value: 4, context: '2 rejected, 1 withdrawn, 1 no response' },
    ]);
  });

  it('leaves out the context line where the metrics have no offer and nothing closed', () => {
    const found = applicationPage([], {
      counts: { open: 1, follow_up: 0, closed: 0, all: 1 },
      metrics: {
        sentThisMonth: 0,
        statuses: { applied: 1, interview: 0, offer: 0, rejected: 0, withdrawn: 0, no_response: 0 },
      },
    });

    expect(appliedMetrics(en.applied, F, found).map((metric) => metric.context)).toEqual([
      '0 this month',
      undefined,
      undefined,
      undefined,
    ]);
  });

  it.each([
    ['open', null, 'Nothing open'],
    ['follow_up', null, 'Nothing to follow up'],
    ['closed', null, 'Nothing closed'],
    ['open', 'pay', 'Nothing matches “pay”'],
  ])('names the empty segment %s with search %s', (segment, q, title) => {
    expect(emptyText(en.applied, segment, q).title).toBe(title);
  });
});

describe('Applied view in Russian', () => {
  const RU = new Formats('ru');

  it('counts the metrics in the forms of their numbers', () => {
    expect(appliedMetrics(ru.applied, RU, applicationPage([]))).toEqual([
      { label: 'Отправлено', value: 10, context: '1 в этом месяце' },
      { label: 'Ждут ответа', value: 4 },
      { label: 'Собеседования', value: 1, context: 'и 1 оффер' },
      {
        label: 'Закрыто',
        value: 4,
        context: 'отказов: 2, отозвано: 1, без ответа: 1',
      },
    ]);
  });

  it.each([
    [1, '6 нояб. · 1 день тишины'],
    [3, '6 нояб. · 3 дня тишины'],
    [25, '6 нояб. · 25 дней тишины'],
  ])('says %s quiet days as %s', (quietDays, when) => {
    const quiet = application({ appliedAt: '2026-11-06', events: [], quietDays });

    expect(lastActivity({ w: ru.applied, f: RU }, quiet, TODAY)).toEqual({
      what: 'Отправлен',
      when,
    });
  });
});
