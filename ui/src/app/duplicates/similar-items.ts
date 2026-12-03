import { DuplicateDecision, Related, RelatedMember } from '../api/duplicate';
import { DuplicateKind } from '../api/vacancy';
import { keyLabel } from '../shared/key-label';
import { SiteMarks } from '../shared/compare/compare';
import { SimilarItem, SimilarSection } from '../shared/related-menu/related-menu';
import { shortDay } from '../review/review-view';
import { beforeTheLog, percent } from './duplicate-words';

const KINDS: Readonly<Record<DuplicateKind, string>> = {
  doubtful: 'possible duplicate',
  parallel: 'parallel',
  reposted: 'repost',
};

const TITLES: Readonly<Record<string, string>> = {
  same: 'same title',
  compatible: 'titles alike',
  different: 'titles differ',
};

/** A site by id, its name, letter and colour; a site without an adapter by its id. */
export function siteOf(sites: SiteMarks, id: string | undefined): SimilarItem['site'] {
  const key = id ?? '';
  return sites[key] ?? { name: key || 'Unknown site', letter: null, color: null };
}

/** A few grey words why a vacancy is in the group: `Text 95% contained, same title`. */
export function shortWhy(member: RelatedMember): string | null {
  const decision = member.decision;
  if (decision === null) {
    const link = member.duplicateOf;
    return link ? beforeTheLog(link.similarity) : null;
  }
  return decisionWhy(decision);
}

function decisionWhy(decision: DuplicateDecision): string {
  const signals = decision.signals;
  if (signals === null) return decision.verdict === 'merged' ? 'Merged by you' : 'Decided by you';
  const title = TITLES[signals.title] ?? signals.title;
  if (signals.reference === 'same') return `Same reference number, ${title}`;
  return `Text ${percent(signals.containment)} contained, ${title}`;
}

/** The group of `currentId` as the menu of similar postings lists it, earliest found first. */
export function similarItems(related: Related, currentId: string, sites: SiteMarks): SimilarItem[] {
  const current = related.members.find((member) => member.vacancy.id === currentId);
  return related.members.map((member) => {
    const section = sectionOf(member, current, currentId);
    const vacancy = member.vacancy;
    return {
      id: vacancy.id,
      site: siteOf(sites, vacancy.sources[0]?.source),
      location: vacancy,
      date: shortDay(vacancy.postedAt ?? vacancy.discoveredAt.slice(0, 10)),
      role: vacancy.role,
      status: keyLabel(vacancy.status),
      section,
      kind: section === 'similar' ? kindOf(member, current) : null,
      why:
        section === 'this' ? null : shortWhy(section === 'primary' && current ? current : member),
    };
  });
}

function sectionOf(
  member: RelatedMember,
  current: RelatedMember | undefined,
  currentId: string,
): SimilarSection {
  if (member.vacancy.id === currentId) return 'this';
  if (current?.mergedInto === member.vacancy.id) return 'primary';
  if (member.mergedInto === currentId) return 'merged';
  return 'similar';
}

/** The kind of the link between the two, else the member's own tie. */
function kindOf(member: RelatedMember, current: RelatedMember | undefined): string | null {
  if (member.mergedInto !== null) return 'merged';
  const link =
    current?.duplicateOf?.vacancyId === member.vacancy.id
      ? current.duplicateOf
      : member.duplicateOf;
  return link ? KINDS[link.kind] : null;
}
