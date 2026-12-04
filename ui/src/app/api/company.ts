import { Schemas } from './schemas';

export type RedFlagFact = Schemas['RedFlagBody'];
export type CompanyBrief = Schemas['CompanyBriefBody'];
export type Company = Schemas['CompanyResponse'];

/** The address of the logo of a company. */
export function logoAddress(companyId: string): string {
  return `/api/companies/${encodeURIComponent(companyId)}/logo`;
}

/** The fields of a company the user sets (`POST`, `PUT /api/companies`). */
export type CompanyEdit = Schemas['CompanyRequest'];
