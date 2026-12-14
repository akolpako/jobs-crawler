import { Company, CompanyEdit } from '../api/company';
import { mineOr, rebaseLines, toWords } from '../settings/rebase';

/** The user's fields of a company as the form edits them. */
export interface CompanyForm {
  name: string;
  /** One alias per line. */
  aliases: string;
  blocked: boolean;
  blockReason: string;
  watched: boolean;
  target: boolean;
  targetCity: string;
  careersUrl: string;
}

export function toForm(company: Company | null): CompanyForm {
  return {
    name: company?.name ?? '',
    aliases: company?.aliases.join('\n') ?? '',
    blocked: company?.blocked !== null && company?.blocked !== undefined,
    blockReason: company?.blocked?.reason ?? '',
    watched: !!company?.watch,
    target: !!company?.target,
    targetCity: company?.target?.city ?? '',
    careersUrl: company?.target?.careersUrl ?? '',
  };
}

/** The fields of the form that differ from the company as saved; none without a company. */
export function formChanges(form: CompanyForm, company: Company | null): number {
  if (!company) return 0;
  const saved = toForm(company);
  return (Object.keys(saved) as (keyof CompanyForm)[]).filter((key) => form[key] !== saved[key])
    .length;
}

/** `mine`, typed against `was`, put on top of `now`: a field the user left alone takes the stored value. */
export function rebaseForm(was: Company, mine: CompanyForm, now: Company): CompanyForm {
  const old = toForm(was);
  const stored = toForm(now);
  const field = <K extends keyof CompanyForm>(key: K) => mineOr(old[key], mine[key], stored[key]);
  return {
    name: field('name'),
    aliases: rebaseLines(was.aliases, mine.aliases, now.aliases),
    blocked: field('blocked'),
    blockReason: field('blockReason'),
    watched: field('watched'),
    target: field('target'),
    targetCity: field('targetCity'),
    careersUrl: field('careersUrl'),
  };
}

const blankToNull = (text: string) => (text.trim() === '' ? null : text.trim());

/** The request of a save; `version` of the company read, none for a new one. */
export function toEdit(form: CompanyForm, version?: number): CompanyEdit {
  return {
    name: form.name.trim(),
    aliases: toWords(form.aliases),
    blocked: form.blocked ? { reason: form.blockReason.trim() } : null,
    watch: form.watched,
    target: form.target
      ? { city: blankToNull(form.targetCity), careersUrl: blankToNull(form.careersUrl) }
      : null,
    ...(version === undefined ? {} : { version }),
  };
}
