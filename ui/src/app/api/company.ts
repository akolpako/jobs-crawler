export interface RedFlagFact {
  readonly fact: string;
  readonly source: string;
  /** Year and month, such as `2026-03`. */
  readonly date: string;
}

export interface CompanyBrief {
  readonly text: string;
  readonly checkedAt: string;
  /** Older than three months; the agent writes it again. */
  readonly stale: boolean;
}

export interface Company {
  readonly id: string;
  readonly name: string;
  readonly aliases: readonly string[];
  /** `null` unless the user blocked it. */
  readonly blocked: { readonly reason: string | null } | null;
  /** On the watch list: its rated vacancies show there instead of their bands. */
  readonly watch: boolean;
  readonly target: { readonly city: string | null; readonly careersUrl: string | null } | null;
  /** `practical`, `algorithmic` or `unknown`. */
  readonly interviewStyle: string;
  readonly redFlags: readonly RedFlagFact[];
  readonly rating: {
    readonly value: number;
    readonly reviews: number | null;
    readonly source: string;
  } | null;
  readonly shortBrief: CompanyBrief | null;
  readonly fullBrief: CompanyBrief | null;
  readonly reapplyAfter: string | null;
  /** The server holds the company's logo (`GET /api/companies/{id}/logo`); without one its initials stand. */
  readonly logo: boolean;
  readonly version: number;
}

/** The address of the logo of a company. */
export function logoAddress(companyId: string): string {
  return `/api/companies/${encodeURIComponent(companyId)}/logo`;
}

/** The fields of a company the user sets (`POST`, `PUT /api/companies`). */
export interface CompanyEdit {
  readonly name: string;
  readonly aliases: readonly string[];
  readonly blocked: { readonly reason: string } | null;
  readonly watch: boolean;
  readonly target: { readonly city: string | null; readonly careersUrl: string | null } | null;
  /** Required to change a stored company. */
  readonly version?: number;
}
