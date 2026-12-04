import { VacancyDetail } from '../api/vacancy';
import { Question } from '../shared/confirm/question';
import { FileRef } from '../shared/files/files';
import { fileKind } from '../vacancy/vacancy-view';
import { shortDay } from '../review/review-view';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';

type PrepareWords = Catalog['prepare'];

/** What this visit did with a vacancy of a list: the row stays, dimmed, until the list is left. */
export type PrepareOutcome =
  | { readonly kind: 'applied'; readonly files: number }
  | {
      readonly kind: 'rejected';
      readonly label: string;
      /** Its application was started: it does not come back to Review. */
      readonly started: boolean;
    };

/** What the row of a decided vacancy says under it. */
export function outcomeText(w: PrepareWords, outcome: PrepareOutcome): string {
  return outcome.kind === 'applied' ? w.appliedToday : w.rejected(outcome.label.toLowerCase());
}

/** The note of the preparation first, then its files; none before the agent started. */
export function preparationFiles(w: Catalog['vacancy'], vacancy: VacancyDetail): FileRef[] {
  const preparation = vacancy.preparation;
  if (!preparation) return [];
  return [
    ...(preparation.notePath ? [{ kind: w.note, path: preparation.notePath }] : []),
    ...preparation.files.map((file) => ({ kind: fileKind(w, file.kind), path: file.path })),
  ];
}

/** The question before Mark applied: it cannot be taken back. */
export function applyQuestion(t: Catalog, vacancy: VacancyDetail): Question {
  const w = t.prepare;
  const files = preparationFiles(t.vacancy, vacancy).length;
  const company = vacancy.company ?? w.aHiddenEmployer;
  return {
    title: w.applyTitle,
    text: w.applyText(vacancy.role, company, files > 0 ? w.files(files) : ''),
    confirm: t.review.actions.markApplied,
  };
}

/** The day of the latest move of the history to `status`, such as `21 Nov`; empty when it never moved there. */
export function dayOf(f: Formats, vacancy: VacancyDetail, status: string): string {
  const change = [...vacancy.history].reverse().find((entry) => entry.to === status);
  return change ? shortDay(f, change.at) : '';
}

/** What a closed vacancy was when the employer took it down, as a sentence ends: `in work`. */
export function closedFrom(w: PrepareWords, vacancy: VacancyDetail): string {
  const from = [...vacancy.history].reverse().find((entry) => entry.to === 'closed')?.from;
  switch (from) {
    case 'shortlisted':
    case 'preparing':
    case 'prepared':
      return w.closedFrom[from];
    default:
      return w.closedFrom.open;
  }
}
