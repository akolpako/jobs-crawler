import { ImportPreview } from '../api/archive';

/** A whole database exported at noon UTC, so the day reads the same in every time zone of the tests. */
export const FULL_PREVIEW: ImportPreview = {
  scope: 'full',
  schemaVersion: 4,
  exportedAt: '2026-11-20T12:00:00Z',
  collections: [
    { collection: 'vacancies', archive: 1204, stored: 1311 },
    { collection: 'runs', archive: 214, stored: 236 },
    { collection: 'companies', archive: 312, stored: 330 },
    { collection: 'towns', archive: 13200, stored: 13200 },
  ],
  reevaluation: 0,
  switchedOnSources: [],
  scheduleEnabled: false,
};

/** A configuration with new criteria over the 7 versions stored: 86 vacancies go back to the checks. */
export const CONFIG_PREVIEW: ImportPreview = {
  scope: 'config',
  schemaVersion: 4,
  exportedAt: null,
  collections: [
    { collection: 'settings', archive: 1, stored: 1 },
    { collection: 'sources', archive: 3, stored: 3 },
    { collection: 'criteria', archive: 1, stored: 7 },
    { collection: 'companies', archive: 47, stored: 330 },
  ],
  reevaluation: 86,
  switchedOnSources: [],
  scheduleEnabled: false,
};

/** The part of `GET /api/sources` that gives the sites their names. */
export const NAMED_SOURCES = [
  { id: 'jobsch', badge: { name: 'jobs.ch', letter: 'J', color: '#1f4fd1' } },
  { id: 'linkedin', badge: { name: 'LinkedIn', letter: 'in', color: '#0a66c2' } },
];

/** The names of `NAMED_SOURCES` by id. */
export const SITE_NAMES = { jobsch: 'jobs.ch', linkedin: 'LinkedIn' };
