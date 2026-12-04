import { Language } from './language';

/** The forms of a word for counts; `other` is the one every language has. */
export type PluralForms = Partial<Record<Intl.LDMLPluralRule, string>> & {
  readonly other: string;
};

/** The form of a word for `n` by the rules of the language: Russian has one, few and many, English and German one. */
export function plural(language: Language, n: number, forms: PluralForms): string {
  return forms[new Intl.PluralRules(language).select(n)] ?? forms.other;
}
