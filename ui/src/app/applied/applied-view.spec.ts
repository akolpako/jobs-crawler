import {
  ago,
  appliedDay,
  appliedMetrics,
  emptyText,
  lastActivity,
  reminderPill,
} from './applied-view';
import { application, applicationPage } from './test-data';

const TODAY = '2026-12-01';

describe('Applied view', () => {
  it.each([
    ['2026-11-06', '6 Nov'],
    ['2025-12-30', '30 Dec 2025'],
  ])('reads the day %s as %s', (iso, said) => {
    expect(appliedDay(iso, TODAY)).toBe(said);
  });

  it.each([
    ['2026-12-01', 'today'],
    ['2026-11-30', 'yesterday'],
    ['2026-11-06', '25 days ago'],
  ])('says %s was %s', (iso, said) => {
    expect(ago(iso, TODAY)).toBe(said);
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
    expect(lastActivity(app, TODAY)).toEqual(said);
  });

  it.each([
    ['follow_up', 'Follow up'],
    ['no_answer', 'No answer'],
  ] as const)('tags the reminder %s', (reminder, text) => {
    expect(reminderPill(application({ reminder }))).toEqual({ text, tone: 'violet' });
  });

  it('tags nothing without a reminder', () => {
    expect(reminderPill(application())).toBeNull();
  });

  it('counts the metrics from the answer', () => {
    expect(appliedMetrics(applicationPage([]))).toEqual([
      { label: 'Sent', value: 10, context: '1 this month' },
      { label: 'Waiting for an answer', value: 4 },
      { label: 'Interviews', value: 1, context: 'and 1 offer' },
      { label: 'Closed', value: 4, context: '2 rejected, 1 withdrawn, 1 no response' },
    ]);
  });

  it('says none where the metrics have nothing', () => {
    const found = applicationPage([], {
      counts: { open: 1, follow_up: 0, closed: 0, all: 1 },
      metrics: {
        sentThisMonth: 0,
        statuses: { applied: 1, interview: 0, offer: 0, rejected: 0, withdrawn: 0, no_response: 0 },
      },
    });

    expect(appliedMetrics(found).map((metric) => metric.context)).toEqual([
      '0 this month',
      undefined,
      'no offer yet',
      'none',
    ]);
  });

  it.each([
    ['open', null, 'Nothing open'],
    ['follow_up', null, 'Nothing to follow up'],
    ['closed', null, 'Nothing closed'],
    ['open', 'pay', 'Nothing matches “pay”'],
  ])('names the empty segment %s with search %s', (segment, q, title) => {
    expect(emptyText(segment, q).title).toBe(title);
  });
});
