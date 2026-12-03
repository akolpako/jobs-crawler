import { DuplicateVacancy, RelatedMember } from '../api/duplicate';
import { JobsApi } from '../api/jobs-api';
import { VacancyDetail } from '../api/vacancy';

/**
 * How two vacancies are tied, which says what the user can do with the pair: `merged` (Split takes `merged` out of
 * its group), `linked` (`later` holds a link to `earlier`: Merge or Not a duplicate) or `none` (Merge puts `later`
 * into `earlier`).
 */
export type PairTie =
  | { readonly kind: 'merged'; readonly merged: string; readonly primary: string }
  | { readonly kind: 'linked'; readonly later: string; readonly earlier: string }
  | { readonly kind: 'none'; readonly later: string; readonly earlier: string };

/** The tie of `a` and `b` by the members of their group; empty members for two vacancies of no group. */
export function pairTie(
  a: DuplicateVacancy,
  b: DuplicateVacancy,
  members: readonly RelatedMember[],
): PairTie {
  const of = (id: string) => members.find((member) => member.vacancy.id === id);
  for (const [one, other] of [
    [a, b],
    [b, a],
  ]) {
    const member = of(one.id);
    if (member?.mergedInto === other.id) {
      return { kind: 'merged', merged: one.id, primary: other.id };
    }
  }
  for (const [one, other] of [
    [a, b],
    [b, a],
  ]) {
    if (of(one.id)?.duplicateOf?.vacancyId === other.id) {
      return { kind: 'linked', later: one.id, earlier: other.id };
    }
  }
  const aFirst = a.discoveredAt <= b.discoveredAt;
  return { kind: 'none', later: aFirst ? b.id : a.id, earlier: aFirst ? a.id : b.id };
}

/** What the user can do with a pair: Split a merged one, Merge, and Not a duplicate on a linked one. */
export type PairAction = 'merge' | 'keep' | 'split';

/** The actions a tie allows, the main one first. */
export function pairActions(tie: PairTie): PairAction[] {
  switch (tie.kind) {
    case 'merged':
      return ['split'];
    case 'linked':
      return ['merge', 'keep'];
    case 'none':
      return ['merge'];
  }
}

/** What an action did, in words. */
export const PAIR_DONE: Readonly<Record<PairAction, string>> = {
  merge: 'Merged. Split undoes it.',
  keep: 'Kept as two vacancies.',
  split: 'Split. The merged one waits for the agent.',
};

/** The request of an action on a tie: the later vacancy merges into the earlier one; Split takes the merged one out. */
export function pairRequest(
  api: JobsApi,
  tie: PairTie,
  action: PairAction,
): Promise<VacancyDetail> | null {
  if (action === 'split') return tie.kind === 'merged' ? api.splitVacancy(tie.merged) : null;
  if (tie.kind === 'merged') return null;
  if (action === 'merge') return api.mergeVacancy(tie.later, tie.earlier);
  return tie.kind === 'linked' ? api.notDuplicate(tie.later) : null;
}
