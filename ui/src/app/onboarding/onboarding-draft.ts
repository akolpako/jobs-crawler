import { isLanguage, Language } from '../i18n/language';
import { AnswersSnapshot, parseAnswers } from './onboarding-answers';

/** Where the browser keeps the answers until the last page writes them; the number is the version of the format. */
export const DRAFT_KEY = 'jobs-crawler.onboarding.v2';
/** The format of the draft; a draft of another one is dropped. */
export const DRAFT_VERSION = 2;
/** The draft of one country, read once as the current format and removed. */
export const DRAFT_V1_KEY = 'jobs-crawler.onboarding.v1';
/** The pages of Onboarding. */
export const PAGES = 10;

/** The answers so far, without the key of the provider and without the CV file, which the browser never keeps. */
export interface OnboardingDraft {
  /** The page open when the draft was written, 1 to {@link PAGES}. */
  readonly page: number;
  /** The farthest page seen. */
  readonly reached: number;
  readonly language: Language;
  /** The country codes of page 2. */
  readonly countries: readonly string[];
  /** The answers of pages 3 to 6; `null` or absent while none was given. */
  readonly answers?: AnswersSnapshot | null;
}

function isPage(value: unknown): value is number {
  return Number.isInteger(value) && (value as number) >= 1 && (value as number) <= PAGES;
}

/** The draft the browser keeps; `null` when there is none or it is of another format, which is removed. */
export function readDraft(storage: Storage | undefined): OnboardingDraft | null {
  const text = storage?.getItem(DRAFT_KEY);
  if (!text) return readFirstFormat(storage);
  const draft = parse(text, DRAFT_VERSION);
  if (!draft) storage?.removeItem(DRAFT_KEY);
  return draft;
}

/** A draft of one country: its country becomes the list, written at once in the current format before it is removed. */
function readFirstFormat(storage: Storage | undefined): OnboardingDraft | null {
  const text = storage?.getItem(DRAFT_V1_KEY);
  if (!text) return null;
  const draft = parse(text, 1);
  if (draft) writeDraft(storage, draft);
  storage?.removeItem(DRAFT_V1_KEY);
  return draft;
}

function strings(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((v) => typeof v === 'string');
}

/** The countries of a stored draft of either format; `null` when they are not there. */
function countriesOf(stored: Record<string, unknown>, version: number): string[] | null {
  if (stored['version'] !== version) return null;
  if (version === 1) {
    return typeof stored['country'] === 'string' ? [stored['country']] : null;
  }
  return strings(stored['countries']) ? stored['countries'] : null;
}

function parse(text: string, version: number): OnboardingDraft | null {
  let stored: unknown;
  try {
    stored = JSON.parse(text);
  } catch {
    return null;
  }
  if (typeof stored !== 'object' || stored === null) return null;
  const record = stored as Record<string, unknown>;
  const { page, reached, language, answers } = record;
  const countries = countriesOf(record, version);
  const valid = countries !== null && isPage(page) && isPage(reached) && isLanguage(language);
  return valid
    ? {
        page,
        reached: Math.max(page, reached),
        language,
        countries,
        answers: parseAnswers(answers),
      }
    : null;
}

export function writeDraft(storage: Storage | undefined, draft: OnboardingDraft): void {
  storage?.setItem(DRAFT_KEY, JSON.stringify({ version: DRAFT_VERSION, ...draft }));
}

export function clearDraft(storage: Storage | undefined): void {
  storage?.removeItem(DRAFT_KEY);
}
