import { en } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { similarItems } from './similar-items';
import { duplicateVacancy, relatedMember, systemDecision } from './test-data';

const FORMATS = new Formats('en-GB');
const SITES = { jobsch: { name: 'jobs.ch', letter: 'J', color: '#e30613' } };

describe('similarItems', () => {
  const primary = relatedMember(duplicateVacancy({ id: 'v1' }));
  const merged = relatedMember(duplicateVacancy({ id: 'v2', status: 'merged' }), {
    mergedInto: 'v1',
    decision: systemDecision(),
  });
  const parallel = relatedMember(duplicateVacancy({ id: 'v3', postedAt: '2026-11-12' }), {
    duplicateOf: { vacancyId: 'v1', similarity: 0.96, kind: 'parallel' },
    decision: systemDecision({ vacancyId: 'v3', verdict: 'parallel' }),
  });
  const old = relatedMember(duplicateVacancy({ id: 'v4' }), {
    duplicateOf: { vacancyId: 'v1', similarity: 0.88, kind: 'reposted' },
  });
  const group = { id: 'v1', members: [primary, merged, parallel, old] };

  it('puts the vacancy itself, those merged into it and the similar ones in their sections', () => {
    const items = similarItems(en, FORMATS, group, 'v1', SITES);

    expect(items.map((item) => [item.id, item.section, item.kind])).toEqual([
      ['v1', 'this', null],
      ['v2', 'merged', null],
      ['v3', 'similar', 'parallel'],
      ['v4', 'similar', 'reposted'],
    ]);
  });

  it('says why each is there, a tie before the log by its similarity', () => {
    const items = similarItems(en, FORMATS, group, 'v1', SITES);

    expect(items.map((item) => item.why)).toEqual([
      null,
      'Text 95% contained, same title',
      'Text 95% contained, same title',
      'Decided before the log: 88% similar.',
    ]);
  });

  it('shows the vacancy a merged one is merged into, why from its own tie', () => {
    const items = similarItems(en, FORMATS, { id: 'v2', members: [primary, merged] }, 'v2', SITES);

    expect(items.map((item) => [item.id, item.section, item.why])).toEqual([
      ['v1', 'primary', 'Text 95% contained, same title'],
      ['v2', 'this', null],
    ]);
  });

  it('names the site, the date and the status', () => {
    const [, , third] = similarItems(en, FORMATS, group, 'v1', SITES);

    expect([third.site, third.date, third.status]).toEqual([
      { name: 'jobs.ch', letter: 'J', color: '#e30613' },
      '12 Nov',
      'New',
    ]);
  });
});
