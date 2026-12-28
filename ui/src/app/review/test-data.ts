import { vacancyPlace } from '../api/place-testing';
import { Company } from '../api/company';
import { Review, ReviewList, ReviewRow } from '../api/review';
import { VacancyDetail, VacancySummary } from '../api/vacancy';

export function row(overrides: Partial<ReviewRow> = {}): ReviewRow {
  return {
    id: 'v1',
    role: 'Tech Lead Payments',
    company: 'Halden Pay AG',
    companyId: 'c1',
    city: 'Zurich',
    places: [vacancyPlace('zurich', 'Zurich', 'Zurich')],
    remoteSpelling: null,
    noPlaceSpelling: null,
    postedAt: '2026-11-13',
    sources: [
      {
        source: 'jobsch',
        externalId: 'e1',
        url: 'https://jobs.example/1',
        postedAt: '2026-11-13',
        lastSeenAt: '2026-11-16T06:00:00Z',
      },
    ],
    attrs: {
      salaryFrom: null,
      salaryTo: null,
      currency: null,
      language: 'English',
      workplace: null,
      employmentType: 'Full-time',
    },
    group: 'green',
    raw: 5,
    score: 79,
    breakdown: '+2 Lead scope; +3 Java, Spring, Kafka = 5, 79/100',
    plus: [
      { n: 1, text: 'Lead scope', weight: 2, label: null, found: null },
      { n: 2, text: 'Java, Spring, Kafka', weight: 3, label: null, found: null },
    ],
    minus: [],
    flags: [],
    summary: 'Leads six engineers.',
    redFlags: [],
    watched: false,
    companyWatched: false,
    duplicate: null,
    rejection: null,
    ...overrides,
  };
}

export function list(
  key: string,
  rows: ReviewRow[],
  overrides: Partial<ReviewList> = {},
): ReviewList {
  return {
    key,
    name: key === 'watch' ? 'Watch list' : `Group ${key}`,
    rule: key === 'watch' ? 'Companies and vacancies on hold' : `Scores of ${key}`,
    count: rows.length,
    rows,
    ...overrides,
  };
}

export function review(lists: ReviewList[]): Review {
  return {
    criteriaVersion: 3,
    lists,
    dedupThreshold: 0.9,
    lastCollects: [],
    applications: { thisMonth: 1, total: 4 },
  };
}

export function detail(overrides: Partial<VacancyDetail> = {}): VacancyDetail {
  return {
    id: 'v1',
    company: 'Halden Pay AG',
    postedCompany: null,
    companyId: 'c1',
    role: 'Tech Lead Payments',
    city: 'Zurich',
    places: [vacancyPlace('zurich', 'Zurich', 'Zurich')],
    remoteSpelling: null,
    noPlaceSpelling: null,
    status: 'new',
    sources: row().sources,
    attrs: row().attrs,
    postedAt: '2026-11-13',
    text: 'About the role\n- Java 21',
    translation: null,
    filter: { verdict: 'pass', rules: [], unconfirmed: [], step: 'filter' },
    rating: {
      group: 'green',
      plus: [1, 2],
      minus: [],
      summary: 'Leads six engineers.',
      raw: 5,
      score: 79,
      plusFound: [],
      minusFound: [],
      minusQuotes: [],
    },
    marks: [],
    flags: [],
    criteriaVersion: 3,
    evaluatedAt: '2026-11-16T06:10:00Z',
    rejectReason: null,
    rejectLabel: null,
    titleMatch: null,
    preparation: null,
    launchId: 'l1',
    lease: null,
    duplicateOf: null,
    mergedInto: null,
    closedReason: null,
    watched: false,
    decisions: [],
    history: [
      {
        at: '2026-11-16T06:00:00Z',
        from: null,
        to: 'discovered',
        by: 'system',
        rules: [],
        closedReason: null,
      },
    ],
    ...overrides,
  };
}

export function company(overrides: Partial<Company> = {}): Company {
  return {
    id: 'c1',
    name: 'Halden Pay AG',
    aliases: [],
    blocked: null,
    watch: false,
    target: null,
    interviewStyle: 'practical',
    redFlags: [],
    rating: { value: 4.1, reviews: 86, source: 'kununu' },
    shortBrief: {
      text: 'Card acquirer for Swiss merchants.',
      checkedAt: '2026-11-10',
      stale: false,
      sources: [],
      searchSuggestions: [],
    },
    fullBrief: null,
    reapplyAfter: null,
    logo: false,
    version: 2,
    ...overrides,
  };
}

/** A vacancy as lists show it: filtered out by Language, from the detail of `detail()`. */
export function summary(overrides: Partial<VacancySummary> = {}): VacancySummary {
  return {
    id: 'v1',
    company: 'Thunersee Versicherung AG',
    role: 'Senior Java Entwickler',
    city: 'Thun',
    places: [vacancyPlace('thun', 'Thun', 'Bern')],
    remoteSpelling: null,
    noPlaceSpelling: null,
    status: 'filtered',
    sources: detail().sources,
    attrs: detail().attrs,
    companyId: null,
    postedAt: '2026-11-14',
    group: null,
    score: null,
    breakdown: null,
    rules: ['language'],
    rulesFound: {},
    titleMatch: null,
    watched: false,
    closedAt: null,
    plus: [],
    minus: [],
    marks: [],
    shortlistedAt: null,
    ...overrides,
  };
}
