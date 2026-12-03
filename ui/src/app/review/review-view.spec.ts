import { languageWords } from './review-view';

describe('languageWords', () => {
  it.each([
    ['de: Fluent', 'German (fluent)'],
    ['de: Fluent, en: Basic knowledge', 'German (fluent), English (basic knowledge)'],
    ['fr: Native language', 'French (native language)'],
    ['English', 'English'],
    ['English, German a plus', 'English, German a plus'],
  ])('reads %j as %j', (language, words) => {
    expect(languageWords(language)).toBe(words);
  });
});
