/*
 * The words Onboarding offers as chips. They are not translated: the sites write them so, in English, German and
 * French, and a search or a title is matched against these very words.
 */

export const ROLE_WORDS: readonly string[] = [
  'developer',
  'software engineer',
  'backend',
  'frontend',
  'full stack',
  'mobile',
  'devops',
  'data engineer',
  'data scientist',
  'QA engineer',
  'tech lead',
  'architect',
  'product manager',
  'UX designer',
];

/** Technologies: a search word among them makes the plus "Stack" of page 6. */
export const TECH_WORDS: readonly string[] = [
  'java',
  'kotlin',
  'spring boot',
  'python',
  'javascript',
  'typescript',
  'react',
  'angular',
  'node.js',
  'go',
  '.net',
  'c#',
  'c++',
  'php',
  'kubernetes',
];

export const LOCAL_WORDS: readonly string[] = [
  'Entwickler',
  'Softwareentwickler',
  'Informatiker',
  'développeur',
  'ingénieur logiciel',
];

/** The search words chosen when Onboarding starts. */
export const FIRST_KEYWORDS: readonly string[] = ['developer', 'java', 'spring boot'];

/** Required words of a title that are common besides the search words. */
export const PASS_WORDS: readonly string[] = [
  'developer',
  'entwickler',
  'engineer',
  'ingenieur',
  'ingénieur',
  'développeur',
  'software',
  'programmer',
  'architect',
  'architekt',
  'lead',
];

export const FAIL_LEVEL_WORDS: readonly string[] = [
  'junior',
  'intern',
  'internship',
  'praktik*',
  'trainee',
  'werkstudent*',
  'lehrstelle',
  'stagiaire',
  'apprenti*',
];

export const FAIL_OTHER_WORDS: readonly string[] = [
  'sales',
  'support',
  'helpdesk',
  'hardware',
  'mechanical',
  'electrical',
  'sap',
  'salesforce',
];

/** The stop words chosen when Onboarding starts. */
export const FIRST_FAIL: readonly string[] = ['junior', 'praktik*'];

/** The longest search word the sources take. */
export const MAX_WORD = 80;

/** From this many search words the count of searches warns. */
export const MANY_KEYWORDS = 8;

/** The three invented titles of the example of page 4. */
export const EXAMPLE_TITLES: readonly string[] = [
  'Senior Java Developer',
  'Junior Java Developer',
  'Sales Manager',
];

/** A word as lists compare it: trimmed and in lower case. */
export function norm(word: string): string {
  return word.trim().toLowerCase();
}

/** Whether `list` holds `word` in any case. */
export function holds(list: readonly string[], word: string): boolean {
  const key = norm(word);
  return list.some((w) => norm(w) === key);
}

/** The list with `word` taken out, in any case. */
export function without(list: readonly string[], word: string): string[] {
  const key = norm(word);
  return list.filter((w) => norm(w) !== key);
}
