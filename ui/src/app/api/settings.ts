import { Schemas } from './schemas';

export type TitleRules = Schemas['TitleRulesBody'];
export type Settings = Schemas['SettingsBody'];
export type Schedule = Schemas['ScheduleBody'];

/** How the vacancies of the titles a pass word let through ended. */
export type TitleOutcomes = Schemas['TitleOutcomesResponse'];
export type PassWordUse = Schemas['PassWordUseResponse'];
export type FailWordUse = Schemas['FailWordUseResponse'];

/** A stored title dropped only by its fail words. */
export type NearPass = Schemas['NearPassResponse'];

/** What the saved title rules do to the stored titles (`GET /api/title-rules/audit`). */
export type TitleAudit = Schemas['TitleAuditResponse'];

/** What rules not saved yet do to the stored titles, against the saved ones. */
export type TitleRulesChange = Schemas['TitleRulesChangeResponse'];
