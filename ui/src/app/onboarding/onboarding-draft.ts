import { isLanguage, Language } from '../i18n/language';
import { AnswersSnapshot, parseAnswers } from './onboarding-answers';

/** Where the browser keeps the answers until the last page writes them; the number is the version of the format. */
export const DRAFT_KEY = 'jobs-crawler.onboarding.v1';
/** The format of the draft; a draft of another one is dropped. */
export const DRAFT_VERSION = 1;
/** The pages of Onboarding. */
export const PAGES = 10;

/** The answers so far, without the key of the provider and without the CV file, which the browser never keeps. */
export interface OnboardingDraft {
  /** The page open when the draft was written, 1 to {@link PAGES}. */
  readonly page: number;
  /** The farthest page seen. */
  readonly reached: number;
  readonly language: Language;
  /** The country code of page 2. */
  readonly country: string;
  /** The answers of pages 3 to 6; `null` or absent while none was given. */
  readonly answers?: AnswersSnapshot | null;
}

function isPage(value: unknown): value is number {
  return Number.isInteger(value) && (value as number) >= 1 && (value as number) <= PAGES;
}

/** The draft the browser keeps; `null` when there is none or it is of another format, which is removed. */
export function readDraft(storage: Storage | undefined): OnboardingDraft | null {
  const text = storage?.getItem(DRAFT_KEY);
  if (!text) return null;
  const draft = parse(text);
  if (!draft) storage?.removeItem(DRAFT_KEY);
  return draft;
}

function parse(text: string): OnboardingDraft | null {
  let stored: unknown;
  try {
    stored = JSON.parse(text);
  } catch {
    return null;
  }
  if (typeof stored !== 'object' || stored === null) return null;
  const { version, page, reached, language, country, answers } = stored as Record<string, unknown>;
  const valid =
    version === DRAFT_VERSION &&
    isPage(page) &&
    isPage(reached) &&
    isLanguage(language) &&
    typeof country === 'string';
  return valid
    ? { page, reached: Math.max(page, reached), language, country, answers: parseAnswers(answers) }
    : null;
}

export function writeDraft(storage: Storage | undefined, draft: OnboardingDraft): void {
  storage?.setItem(DRAFT_KEY, JSON.stringify({ version: DRAFT_VERSION, ...draft }));
}

export function clearDraft(storage: Storage | undefined): void {
  storage?.removeItem(DRAFT_KEY);
}
