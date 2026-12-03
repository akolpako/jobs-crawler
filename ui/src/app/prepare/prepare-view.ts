import { VacancyDetail } from '../api/vacancy';
import { Question } from '../shared/confirm/question';
import { FileRef } from '../shared/files/files';
import { keyLabel } from '../shared/key-label';
import { shortDay } from '../review/review-view';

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
export function outcomeText(outcome: PrepareOutcome): string {
  return outcome.kind === 'applied'
    ? 'Applied today.'
    : `Rejected: ${outcome.label.toLowerCase()}.`;
}

/** `two files`, `one file`; a number past five as digits. */
export function countWord(n: number, word: string): string {
  const said = ['no', 'one', 'two', 'three', 'four', 'five'][n] ?? `${n}`;
  return `${said} ${word}${n === 1 ? '' : 's'}`;
}

/** The note of the preparation first, then its files; none before the agent started. */
export function preparationFiles(vacancy: VacancyDetail): FileRef[] {
  const preparation = vacancy.preparation;
  if (!preparation) return [];
  return [
    ...(preparation.notePath ? [{ kind: 'Note', path: preparation.notePath }] : []),
    ...preparation.files.map((file) => ({ kind: keyLabel(file.kind), path: file.path })),
  ];
}

/** The question before Mark applied: it cannot be taken back. */
export function applyQuestion(vacancy: VacancyDetail): Question {
  const files = preparationFiles(vacancy).length;
  const company = vacancy.company ?? 'a hidden employer';
  const withFiles = files > 0 ? ` and its ${countWord(files, 'file')}` : '';
  return {
    title: 'Mark as applied?',
    text: `${vacancy.role} at ${company} moves to Applied with today as the day it was sent${withFiles}. This cannot be taken back.`,
    confirm: 'Mark applied',
  };
}

/** The day of the latest move of the history to `status`, such as `21 Nov`; empty when it never moved there. */
export function dayOf(vacancy: VacancyDetail, status: string): string {
  const change = [...vacancy.history].reverse().find((entry) => entry.to === status);
  return change ? shortDay(change.at) : '';
}

/** What a closed vacancy was when the employer took it down, as a sentence ends: `in work`. */
export function closedFrom(vacancy: VacancyDetail): string {
  const from = [...vacancy.history].reverse().find((entry) => entry.to === 'closed')?.from;
  switch (from) {
    case 'shortlisted':
      return 'not started yet';
    case 'preparing':
      return 'in work';
    case 'prepared':
      return 'ready to apply';
    default:
      return 'open';
  }
}
