import { DuplicateDecision, Related, RelatedMember } from '../api/duplicate';
import { statusWord } from '../shared/status-words';
import { SiteMarks } from '../shared/compare/compare';
import { SimilarItem, SimilarKind, SimilarSection } from '../shared/related-menu/related-menu';
import { shortDay } from '../review/review-view';
import { beforeTheLog, percent } from './duplicate-words';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

type Words = Catalog['duplicates'];

/** A site by id, its name, letter and colour; a site without an adapter by its id. */
export function siteOf(
  unknown: string,
  sites: SiteMarks,
  id: string | undefined,
): SimilarItem['site'] {
  const key = id ?? '';
  return sites[key] ?? { name: key || unknown, letter: null, color: null };
}

/** A few grey words why a vacancy is in the group: `Text 95% contained, same title`. */
export function shortWhy(w: Words, member: RelatedMember): string | null {
  const decision = member.decision;
  if (decision === null) {
    const link = member.duplicateOf;
    return link ? beforeTheLog(w, link.similarity) : null;
  }
  return decisionWhy(w, decision);
}

function decisionWhy(w: Words, decision: DuplicateDecision): string {
  const signals = decision.signals;
  if (signals === null) return decision.verdict === 'merged' ? w.mergedByYou : w.decidedByYouCap;
  const title = w.titles[signals.title] ?? signals.title;
  if (signals.reference === 'same') return w.sameReferenceWhy(title);
  return w.containedWhy(percent(signals.containment), title);
}

/** The group of `currentId` as the menu of similar postings lists it, earliest found first. */
export function similarItems(
  t: Catalog,
  f: Formats,
  related: Related,
  currentId: string,
  sites: SiteMarks,
): SimilarItem[] {
  const current = related.members.find((member) => member.vacancy.id === currentId);
  return related.members.map((member) => {
    const section = sectionOf(member, current, currentId);
    const vacancy = member.vacancy;
    return {
      id: vacancy.id,
      site: siteOf(t.shared.unknownSite, sites, vacancy.sources[0]?.source),
      location: vacancy,
      date: shortDay(f, vacancy.postedAt ?? vacancy.discoveredAt.slice(0, 10)),
      role: vacancy.role,
      status: statusWord(t.shared, vacancy.status),
      section,
      kind: section === 'similar' ? kindOf(member, current) : null,
      why:
        section === 'this'
          ? null
          : shortWhy(t.duplicates, section === 'primary' && current ? current : member),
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
function kindOf(member: RelatedMember, current: RelatedMember | undefined): SimilarKind | null {
  if (member.mergedInto !== null) return 'merged';
  const link =
    current?.duplicateOf?.vacancyId === member.vacancy.id
      ? current.duplicateOf
      : member.duplicateOf;
  return link ? link.kind : null;
}
