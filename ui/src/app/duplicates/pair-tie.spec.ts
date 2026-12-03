import { pairActions, pairTie } from './pair-tie';
import { duplicateVacancy, relatedMember } from './test-data';

const EARLIER = duplicateVacancy({ id: 'v1', discoveredAt: '2026-11-12T06:00:00Z' });
const LATER = duplicateVacancy({ id: 'v2', discoveredAt: '2026-11-13T06:00:00Z' });

describe('pairTie', () => {
  it('finds the merged one of a pair, whichever side it is on', () => {
    const members = [relatedMember(EARLIER), relatedMember(LATER, { mergedInto: 'v1' })];

    expect(pairTie(EARLIER, LATER, members)).toEqual({
      kind: 'merged',
      merged: 'v2',
      primary: 'v1',
    });
  });

  it('finds the one holding the link', () => {
    const members = [
      relatedMember(EARLIER),
      relatedMember(LATER, { duplicateOf: { vacancyId: 'v1', similarity: 0.7, kind: 'doubtful' } }),
    ];

    expect(pairTie(EARLIER, LATER, members)).toEqual({
      kind: 'linked',
      later: 'v2',
      earlier: 'v1',
    });
  });

  it('orders an untied pair by when each was found', () => {
    expect(pairTie(LATER, EARLIER, [])).toEqual({ kind: 'none', later: 'v2', earlier: 'v1' });
  });
});

describe('pairActions', () => {
  it.each([
    [{ kind: 'merged', merged: 'v2', primary: 'v1' } as const, ['split']],
    [{ kind: 'linked', later: 'v2', earlier: 'v1' } as const, ['merge', 'keep']],
    [{ kind: 'none', later: 'v2', earlier: 'v1' } as const, ['merge']],
  ])('offers what the tie %o allows', (tie, actions) => {
    expect(pairActions(tie)).toEqual(actions);
  });
});
