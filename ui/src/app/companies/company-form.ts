import { Company, CompanyEdit } from '../api/company';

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

const blankToNull = (text: string) => (text.trim() === '' ? null : text.trim());

/** The request of a save; `version` of the company read, none for a new one. */
export function toEdit(form: CompanyForm, version?: number): CompanyEdit {
  return {
    name: form.name.trim(),
    aliases: form.aliases
      .split('\n')
      .map((alias) => alias.trim())
      .filter((alias) => alias !== ''),
    blocked: form.blocked ? { reason: form.blockReason.trim() } : null,
    watch: form.watched,
    target: form.target
      ? { city: blankToNull(form.targetCity), careersUrl: blankToNull(form.careersUrl) }
      : null,
    ...(version === undefined ? {} : { version }),
  };
}
