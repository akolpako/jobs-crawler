import { de } from '../i18n/de';
import { ru } from '../i18n/ru';
import { CriteriaVersion } from '../api/criteria';
import { StatusChange, VacancyDetail, VacancyStatus } from '../api/vacancy';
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

type Rating = NonNullable<VacancyDetail['rating']>;

const MARKS = en.shared.marks;

const VERSION: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    {
      key: 'language',
      label: 'Language',
      fail: 'German B2+',
      unclear: 'German text',
      pass: null,
      countries: [],
    },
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

const RATED: Rating = {
  group: 'yellow',
  plus: [1, 2],
  minus: [2],
  summary: '',
  raw: 2,
  score: 58,
  plusFound: [],
  minusFound: [],
  minusQuotes: [],
};

const OLD_RATED: Omit<Rating, 'plusFound' | 'minusFound'> = {
  group: 'yellow',
  plus: [1, 2],
  minus: [2],
  summary: '',
  raw: 2,
  score: 58,
  minusQuotes: [],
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
      { kind: 'plus', text: 'Lead scope', hint: 'Lead scope' },
      { kind: 'plus', text: 'Plus 7', hint: 'Plus 7' },
      { kind: 'minus', text: 'Consulting', hint: 'Consulting: body leasing', n: 2 },
      { kind: 'mark', text: 'Language', hint: 'German text' },
      { kind: 'mark', text: 'Start date unclear', hint: MARKS.otherHint },
      { kind: 'mark', text: 'Office', hint: MARKS.goneRuleHint },
      { kind: 'system', text: MARKS.system['quote_not_found'], hint: MARKS.systemHint },
    ]);
  });

  it('names a plus or minus by what the text shows, joined by its number, and quotes the rule in the bubble', () => {
    const vacancy = detail({
      rating: {
        ...RATED,
        plusFound: [{ n: 2, words: 'Java, Spring' }],
        minusFound: [{ n: 2, words: 'Body leasing' }],
      },
    });

    expect(ratingChips(en.shared, vacancy, VERSION).slice(0, 3)).toEqual([
      { kind: 'plus', text: 'Lead scope', hint: 'Lead scope' },
      { kind: 'plus', text: 'Java, Spring', hint: 'Java, Spring, Kafka' },
      { kind: 'minus', text: 'Body leasing', hint: 'Consulting: body leasing', n: 2 },
    ]);
  });

  it('names every plus and minus by its rule for an old rating without findings', () => {
    const vacancy = detail({ rating: OLD_RATED as Rating });

    expect(ratingChips(en.shared, vacancy, VERSION).slice(0, 3)).toEqual([
      { kind: 'plus', text: 'Lead scope', hint: 'Lead scope' },
      { kind: 'plus', text: 'Java, Spring, Kafka', hint: 'Java, Spring, Kafka' },
      { kind: 'minus', text: 'Consulting', hint: 'Consulting: body leasing', n: 2 },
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
      '+2 Lead scope; 0 Plus 7; −3 Consulting = −1, 25/100',
    );
  });

  it('names its parts as the chips do', () => {
    const vacancy = detail({
      rating: { ...RATED, plusFound: [{ n: 1, words: 'Senior with ownership' }], minusFound: [] },
    });

    expect(ratingBreakdown(en.shared, vacancy, VERSION)).toBe(
      '+2 Senior with ownership; +3 Java, Spring, Kafka; −3 Consulting = 2, 58/100',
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
    closedReason: StatusChange['closedReason'] = null,
  ): StatusChange => ({
    at: '2026-11-16T06:00:00Z',
    from,
    to,
    by,
    rules,
    closedReason,
  });

  it('names the rules of a move to filtered', () => {
    expect(
      historyEvents(en.vacancy, [change('fetched', 'filtered', 'agent', ['level', 'language'])]),
    ).toEqual([
      { date: '2026-11-16T06:00:00Z', status: 'Filtered out: Level, Language', text: 'agent' },
    ]);
  });

  it('does not put a block of the company down to the card', () => {
    const blocked = change('discovered', 'filtered', 'system', ['company_blocked']);

    expect(historyEvents(en.vacancy, [blocked])[0].status).toBe('Filtered out: Company blocked');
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
    ['discovered', 'filtered', 'Filtered out by the card'],
    ['filtered', 'discovered', 'Back in the queue for its text'],
    ['passed', 'filtered', 'Filtered out at the rating step'],
    ['filtered', 'fetched', 'Back in the queue of the filters'],
    ['new', 'fetched', 'Back in the queue of the filters'],
    ['passed', 'new', 'Rated'],
    ['rejected', 'new', 'Returned to Review'],
    ['new', 'closed', 'Taken down by the employer'],
    ['fetched', 'merged', 'Merged into an earlier posting'],
    ['merged', 'fetched', 'Split from the posting it was merged into'],
    ['closed', 'discovered', 'Shown in a search again'],
  ])('reads a move from %s to %s as %j', (from, to, words) => {
    expect(historyEvents(en.vacancy, [change(from, to, 'agent')])[0]).toEqual({
      date: '2026-11-16T06:00:00Z',
      status: words,
      text: 'agent',
    });
  });

  it.each<[StatusChange['closedReason'], string]>([
    ['unseen', 'Closed: no search showed it for 30 days'],
    ['taken_down', 'Taken down by the employer'],
    [null, 'Taken down by the employer'],
  ])('reads a close with the reason %j as %j', (reason, words) => {
    const close = change('discovered', 'closed', 'system', [], reason);

    expect(historyEvents(en.vacancy, [close])[0].status).toBe(words);
  });

  it.each([
    [
      de,
      'Geschlossen: 30 Tage lang in keiner Suche erschienen',
      'Wieder in einer Suche erschienen',
    ],
    [en, 'Closed: no search showed it for 30 days', 'Shown in a search again'],
    [ru, 'Закрыта: 30 дней не появлялась в поиске', 'Снова появилась в поиске'],
  ])('tells an unseen close and the return by the catalog', (catalog, closed, again) => {
    const events = historyEvents(catalog.vacancy, [
      change('discovered', 'closed', 'system', [], 'unseen'),
      change('closed', 'discovered'),
    ]);

    expect(events.map((event) => event.status)).toEqual([closed, again]);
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
        {
          at: '2026-11-16T06:00:00Z',
          from: 'new',
          to: 'shortlisted',
          by: 'user',
          rules: [],
          closedReason: null,
        },
      ]),
      systemChip(ru.shared, 'quote_not_found').text,
    ]).toEqual([
      [{ date: '2026-11-16T06:00:00Z', status: 'В шорт-листе', text: 'вы' }],
      ru.shared.marks.system['quote_not_found'],
    ]);
  });
});
