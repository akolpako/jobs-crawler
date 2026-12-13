import {
  appliedDay,
  emptyText,
  lastActivity,
  reminderPill,
  rowStatusPill,
  segmentHints,
  when,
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
    ['2026-11-06', '6 Nov'],
  ])('says the day %s as %s', (iso, said) => {
    expect(when(en.applied, F, iso, TODAY)).toBe(said);
  });

  it.each([
    [application(), { what: '', when: 'no news for 25 days' }],
    [
      application({
        events: [{ at: '2026-11-30', status: 'interview', note: null }],
        quietDays: 1,
      }),
      { what: 'Interview', when: 'yesterday · no news for 1 day' },
    ],
    [
      application({
        status: 'rejected',
        events: [{ at: '2026-11-20', status: 'rejected', note: 'After the round.' }],
        quietDays: null,
      }),
      { what: 'After the round.', when: '20 Nov' },
    ],
    [application({ reminder: 'follow_up', quietDays: 25 }), { what: '', when: '' }],
    [application({ quietDays: 0, appliedAt: TODAY }), { what: '', when: '' }],
  ])('tells the last activity of %o', (app, said) => {
    expect(lastActivity({ w: en.applied, f: F }, app, TODAY)).toEqual(said);
  });

  it('prints no tag for Applied, the default', () => {
    expect(rowStatusPill(en.applied, 'applied')).toBeNull();
    expect(rowStatusPill(en.applied, 'offer')).toEqual({ text: 'Offer', tone: 'violet' });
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

  it('tells what the counts of Open, Follow up and Closed hold', () => {
    expect(segmentHints(en.applied, F, applicationPage([]))).toEqual({
      open: 'Applied: 4, Interview: 1, Offer: 1',
      follow_up: 'To follow up: 1, No answer after a follow-up: 1',
      closed: 'Rejected: 2, Withdrawn: 1, No answer: 1',
    });
  });

  it.each([
    [{ follow_up: 3, no_answer: 2 }, 'To follow up: 3, No answer after a follow-up: 2'],
    [{ follow_up: 3, no_answer: 0 }, 'To follow up: 3'],
    [{ follow_up: 0, no_answer: 2 }, 'No answer after a follow-up: 2'],
    [{ follow_up: 0, no_answer: 0 }, undefined],
  ])('prints no zero of the reminders %o', (reminders, expected) => {
    const found = applicationPage([], { reminders });

    expect(segmentHints(en.applied, F, found).follow_up).toBe(expected);
  });

  it('leaves out statuses without applications and a segment without any', () => {
    const found = applicationPage([], {
      metrics: {
        sentThisMonth: 0,
        statuses: { applied: 1, interview: 0, offer: 0, rejected: 0, withdrawn: 0, no_response: 0 },
      },
    });

    expect(segmentHints(en.applied, F, found)).toEqual({
      open: 'Applied: 1',
      follow_up: 'To follow up: 1, No answer after a follow-up: 1',
      closed: undefined,
    });
  });

  it.each([
    ['open', null, { title: 'Nothing open' }],
    [
      'follow_up',
      null,
      {
        title: 'Nothing to follow up',
        text: 'An application waits for a follow-up after 14 quiet days.',
      },
    ],
    ['closed', null, { title: 'Nothing closed' }],
    ['follow_up', 'pay', { title: 'Nothing matches “pay”' }],
  ])('names the empty segment %s with search %s', (segment, q, said) => {
    expect(emptyText(en.applied, segment, q)).toEqual(said);
  });
});

describe('Applied view in Russian', () => {
  const RU = new Formats('ru');

  it.each([
    [1, 'без новостей 1 день'],
    [3, 'без новостей 3 дня'],
    [25, 'без новостей 25 дней'],
  ])('says %s quiet days as %s', (quietDays, said) => {
    const quiet = application({ appliedAt: '2026-11-06', events: [], quietDays });

    expect(lastActivity({ w: ru.applied, f: RU }, quiet, TODAY)).toEqual({ what: '', when: said });
  });
});
