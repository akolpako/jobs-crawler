import { vacancyPlace } from '../api/place-testing';
import {
  Comparison,
  DuplicateDecision,
  DuplicatePair,
  DuplicateVacancy,
  PairSignals,
  RelatedMember,
} from '../api/duplicate';

/** A vacancy of a pair: on jobs.ch in Zurich, found on 13 Nov. */
export function duplicateVacancy(overrides: Partial<DuplicateVacancy> = {}): DuplicateVacancy {
  return {
    id: 'v1',
    role: 'Tech Lead Payments',
    company: 'Halden Pay AG',
    companyId: 'c1',
    city: 'Zurich',
    places: [vacancyPlace('zurich', 'Zurich', 'Zurich')],
    remoteSpelling: null,
    noPlaceSpelling: null,
    status: 'new',
    sources: [
      {
        source: 'jobsch',
        externalId: 'e1',
        url: 'https://jobs.example/1',
        postedAt: '2026-11-13',
        lastSeenAt: '2026-11-16T06:00:00Z',
      },
    ],
    postedAt: '2026-11-13',
    discoveredAt: '2026-11-13T06:00:00Z',
    ...overrides,
  };
}

/** What the server read of a pair that merged: 95% contained, same title and place, on another site. */
export function signals(overrides: Partial<PairSignals> = {}): PairSignals {
  return {
    containment: 0.95,
    jaccard: 0.79,
    lengthRatio: 0.88,
    words: [412, 468],
    title: 'same',
    levelConflict: false,
    place: 'same',
    reference: 'none',
    sameSite: false,
    otherListed: true,
    otherStatus: 'open',
    ...overrides,
  };
}

/** An entry of the server on 13 Nov at 07:02 Zurich time. */
export function systemDecision(overrides: Partial<DuplicateDecision> = {}): DuplicateDecision {
  const vacancyId = overrides.vacancyId ?? 'v2';
  const otherId = overrides.otherId ?? 'v1';
  return {
    at: '2026-11-13T06:02:00Z',
    by: 'system',
    vacancyId,
    otherId,
    pairKey: vacancyId < otherId ? `${vacancyId}:${otherId}` : `${otherId}:${vacancyId}`,
    verdict: 'merged',
    rule: 'strong_text',
    runId: 'r1',
    signals: signals(),
    threshold: 0.9,
    ...overrides,
  };
}

/** An entry of the user, with no signals. */
export function userDecision(overrides: Partial<DuplicateDecision> = {}): DuplicateDecision {
  return systemDecision({
    by: 'user',
    rule: 'user',
    runId: null,
    signals: null,
    threshold: null,
    at: '2026-11-13T20:40:00Z',
    ...overrides,
  });
}

export function relatedMember(
  vacancy: DuplicateVacancy,
  overrides: Partial<Omit<RelatedMember, 'vacancy'>> = {},
): RelatedMember {
  return { vacancy, mergedInto: null, duplicateOf: null, decision: null, ...overrides };
}

/** A pair whose later posting `v2` on LinkedIn merged into `v1` on jobs.ch. */
export function duplicatePair(overrides: Partial<DuplicatePair> = {}): DuplicatePair {
  const decision = systemDecision();
  return {
    decision,
    checked: decision,
    vacancy: duplicateVacancy({
      id: 'v2',
      role: 'Tech Lead, Payments Platform',
      status: 'merged',
      discoveredAt: '2026-11-13T06:01:00Z',
      sources: [
        {
          source: 'linkedin',
          externalId: 'l1',
          url: 'https://linkedin.example/1',
          postedAt: '2026-11-13',
          lastSeenAt: '2026-11-16T06:00:00Z',
        },
      ],
    }),
    other: duplicateVacancy(),
    ...overrides,
  };
}

/** Two texts with a part in common, a part of their own and a line our adapter adds. */
export function comparison(overrides: Partial<Comparison> = {}): Comparison {
  return {
    vacancy: {
      vacancy: duplicateVacancy({ id: 'v2', status: 'merged' }),
      text: 'Lead the team. Kafka too.',
      chunks: [
        { start: 0, end: 14, kind: 'common' },
        { start: 15, end: 25, kind: 'own' },
      ],
    },
    other: {
      vacancy: duplicateVacancy(),
      text: 'Lead the team.\nSeniority level: Senior',
      chunks: [
        { start: 0, end: 14, kind: 'common' },
        { start: 15, end: 39, kind: 'skipped' },
      ],
    },
    containment: 0.95,
    lengthRatio: 0.88,
    jaccard: 0.79,
    words: [412, 468],
    ...overrides,
  };
}
