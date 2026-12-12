import { ru } from '../i18n/ru';
import { CriteriaVersion } from '../api/criteria';
import { StatusChange, VacancyStatus } from '../api/vacancy';
import { detail } from '../review/test-data';
import { en } from '../i18n/en';
import {
  historyEvents,
  ratingBreakdown,
  ratingChips,
  recentRedFlags,
  statusActions,
  systemChip,
} from './vacancy-view';

const MARKS = en.shared.marks;

const VERSION: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    { key: 'language', label: 'Language', fail: 'German B2+', unclear: 'German text', pass: null },
  ],
  plus: [
    { n: 1, text: 'Lead scope', weight: 2, label: null },
    { n: 2, text: 'Java, Spring, Kafka', weight: 3, label: null },
  ],
  minus: [{ n: 2, text: 'Consulting: body leasing', weight: -3, label: null }],
  notes: '',
  lowest: -3,
  highest: 5,
  bands: [],
};

describe('ratingChips', () => {
  it('reads the numbers and the marks by the version the vacancy was rated by, each mark with its unclear text', () => {
    const vacancy = detail({
      rating: {
        group: 'yellow',
        plus: [1, 7],
        minus: [2],
        summary: '',
        raw: -1,
        score: 25,
        plusFound: [],
        minusFound: [],
        minusQuotes: [],
      },
      marks: [
        { key: 'language', text: null },
        { key: 'other', text: 'Start date unclear' },
        { key: 'office', text: null },
      ],
      flags: ['quote_not_found'],
    });

    expect(ratingChips(en.shared, vacancy, VERSION)).toEqual([
      { kind: 'plus', text: 'Lead scope' },
      { kind: 'plus', text: 'Plus 7' },
      { kind: 'minus', text: 'Consulting: body leasing', n: 2 },
      { kind: 'mark', text: 'Language', hint: 'German text' },
      { kind: 'mark', text: 'Start date unclear', hint: MARKS.otherHint },
      { kind: 'mark', text: 'Office', hint: MARKS.goneRuleHint },
      { kind: 'system', text: MARKS.system['quote_not_found'], hint: MARKS.systemHint },
    ]);
  });
});

describe('recentRedFlags', () => {
  it('keeps the red flags of the last 12 months', () => {
    const flags = [
      { fact: 'New', source: 's', date: '2026-03' },
      { fact: 'Old', source: 's', date: '2025-10' },
    ];

    expect(recentRedFlags(flags, new Date('2026-11-19T10:00:00Z'))).toEqual([flags[0]]);
  });
});

describe('ratingBreakdown', () => {
  it('weighs the numbers by the version the vacancy was rated by', () => {
    const vacancy = detail({
      rating: {
        group: 'red',
        plus: [1, 7],
        minus: [2],
        summary: '',
        raw: -1,
        score: 25,
        plusFound: [],
        minusFound: [],
        minusQuotes: [],
      },
    });

    expect(ratingBreakdown(en.shared, vacancy, VERSION)).toBe(
      '+2 Lead scope, 0 Plus 7, −3 Consulting = −1, 25/100',
    );
  });

  it('is null in the watch group', () => {
    const vacancy = detail({
      rating: {
        group: 'watch',
        plus: [],
        minus: [],
        summary: '',
        raw: null,
        score: null,
        plusFound: [],
        minusFound: [],
        minusQuotes: [],
      },
    });

    expect(ratingBreakdown(en.shared, vacancy, VERSION)).toBeNull();
  });
});

describe('historyEvents', () => {
  const change = (
    from: VacancyStatus | null,
    to: VacancyStatus,
    by: StatusChange['by'] = 'system',
    rules: string[] = [],
  ): StatusChange => ({
    at: '2026-11-16T06:00:00Z',
    from,
    to,
    by,
    rules,
  });

  it('names the rules of a move to filtered', () => {
    expect(
      historyEvents(en.vacancy, [change('fetched', 'filtered', 'agent', ['level', 'language'])]),
    ).toEqual([
      { date: '2026-11-16T06:00:00Z', status: 'Filtered out: Level, Language', text: 'agent' },
    ]);
  });

  it('says what happened and who did it', () => {
    expect(
      historyEvents(en.vacancy, [change(null, 'discovered'), change('new', 'shortlisted', 'user')]),
    ).toEqual([
      { date: '2026-11-16T06:00:00Z', status: 'Found', text: 'system' },
      { date: '2026-11-16T06:00:00Z', status: 'Shortlisted', text: 'you' },
    ]);
  });

  it.each<[VacancyStatus | null, VacancyStatus, string]>([
    [null, 'title_rejected', 'Filtered by the title filter'],
    ['discovered', 'fetched', 'Text downloaded'],
    ['title_rejected', 'discovered', 'Let through by the title filter'],
    ['fetched', 'passed', 'Passed the filter'],
    ['fetched', 'filtered', 'Filtered out'],
    ['passed', 'filtered', 'Filtered out at the rating step'],
    ['filtered', 'fetched', 'Back in the queue of the filters'],
    ['new', 'fetched', 'Back in the queue of the filters'],
    ['passed', 'new', 'Rated'],
    ['rejected', 'new', 'Returned to Review'],
    ['new', 'closed', 'Taken down by the employer'],
    ['fetched', 'merged', 'Merged into an earlier posting'],
    ['merged', 'fetched', 'Split from the posting it was merged into'],
  ])('reads a move from %s to %s as %j', (from, to, words) => {
    expect(historyEvents(en.vacancy, [change(from, to, 'agent')])[0]).toEqual({
      date: '2026-11-16T06:00:00Z',
      status: words,
      text: 'agent',
    });
  });
});

describe('statusActions', () => {
  it('offers what the status allows', () => {
    expect(statusActions('new')).toEqual({
      shortlist: true,
      reject: true,
      applied: false,
      backToReview: false,
      returnToQueue: false,
    });
    expect(statusActions('prepared')).toEqual({
      shortlist: false,
      reject: true,
      applied: true,
      backToReview: false,
      returnToQueue: false,
    });
    expect(statusActions('filtered')).toEqual({
      shortlist: false,
      reject: false,
      applied: false,
      backToReview: false,
      returnToQueue: true,
    });
    expect(statusActions('applied')).toEqual({
      shortlist: false,
      reject: false,
      applied: false,
      backToReview: false,
      returnToQueue: false,
    });
  });

  it('takes a shortlisted or rejected vacancy back to Review, unless it was prepared', () => {
    expect(statusActions('shortlisted').backToReview).toBe(true);
    expect(statusActions('rejected')).toEqual({
      shortlist: false,
      reject: false,
      applied: false,
      backToReview: true,
      returnToQueue: false,
    });
    expect(statusActions('rejected', true).backToReview).toBe(false);
  });
});

describe('in Russian', () => {
  it('tells the history and names a flag of the server by the catalog', () => {
    expect([
      historyEvents(ru.vacancy, [
        { at: '2026-11-16T06:00:00Z', from: 'new', to: 'shortlisted', by: 'user', rules: [] },
      ]),
      systemChip(ru.shared, 'quote_not_found').text,
    ]).toEqual([
      [{ date: '2026-11-16T06:00:00Z', status: 'В шорт-листе', text: 'вы' }],
      ru.shared.marks.system['quote_not_found'],
    ]);
  });
});
