import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import {
  asProposed,
  defaultRules,
  failText,
  firstGap,
  flagText,
  HardRule,
  ownRule,
  RuleScope,
  ruleMessage,
  shownGap,
} from './hard-rules';

const W = en.onboarding.rules;
const SWITZERLAND: RuleScope = {
  languages: ['English', 'Deutsch', 'Français', 'Italiano'],
  firstLanguages: ['English', 'Deutsch'],
  countries: ['Switzerland'],
};
const SWITZERLAND_AND_SPAIN: RuleScope = {
  languages: ['English', 'Deutsch', 'Français', 'Italiano', 'Español'],
  firstLanguages: ['English', 'Deutsch', 'Español'],
  countries: ['Switzerland', 'Spain'],
};

function rule(key: string, scope = SWITZERLAND): HardRule {
  return defaultRules(scope).find((r) => r.key === key)!;
}

describe('hard rules', () => {
  it('builds the lines of Level and Languages from the choice, in the language of the catalog', () => {
    expect(failText(rule('level'), W, SWITZERLAND)).toBe('Junior, Mid, internships');
    expect(failText(rule('level'), ru.onboarding.rules, SWITZERLAND)).toBe(
      'Junior, Mid, стажировки',
    );
    expect(failText(rule('language'), W, SWITZERLAND)).toBe(
      'Français or Italiano required at level B2 or above',
    );
    expect(flagText(rule('language'), W, SWITZERLAND)).toContain('Français or Italiano');
    expect(
      failText(
        { ...rule('language'), picks: ['English', 'Deutsch', 'Français', 'Italiano'] },
        W,
        SWITZERLAND,
      ),
    ).toBe('');
  });

  it('keeps the default texts until the user writes their own', () => {
    expect(failText(rule('country'), W, SWITZERLAND)).toBe(
      'the employer or the office is outside Switzerland',
    );
    expect(flagText(rule('office'), W, SWITZERLAND)).toBe(W.flags.office);
    expect(failText({ ...rule('domain'), fail: 'defence' }, W, SWITZERLAND)).toBe(
      'the main business of the company: defence',
    );
  });

  it('blocks Role on without its text', () => {
    const rules = defaultRules(SWITZERLAND).map((r) => (r.key === 'role' ? { ...r, on: true } : r));

    expect(firstGap(rules, W)?.rule.key).toBe('role');
    expect(ruleMessage(rules, 6, W)).toBe(W.lacks.writeOrOff);
    expect(shownGap(rules, 6, W)).toBe(true);
  });

  it('shows what an own rule lacks only once the user left it', () => {
    const rules = [...defaultRules(SWITZERLAND), ownRule('Own rule')];

    expect(firstGap(rules, W)?.gap).toBe('fail');
    expect(shownGap(rules, 8, W)).toBe(false);
    expect(ruleMessage(rules, 8, W)).toBe(W.lacks.fail);
    expect(
      shownGap([...defaultRules(SWITZERLAND), { ...ownRule('Own rule'), touched: true }], 8, W),
    ).toBe(true);
  });

  it('refuses an own rule with the name of another rule or without a name', () => {
    const twice = [...defaultRules(SWITZERLAND), { ...ownRule('office'), fail: 'travel' }];
    const nameless = [...defaultRules(SWITZERLAND), { ...ownRule(' '), fail: 'travel' }];

    expect(firstGap(twice, W)?.gap).toBe('twice');
    expect(firstGap(nameless, W)?.gap).toBe('name');
  });

  it('is as proposed until a rule changes, whatever is open', () => {
    expect(
      asProposed(
        defaultRules(SWITZERLAND).map((r) => ({ ...r, open: true })),
        SWITZERLAND,
      ),
    ).toBe(true);
    expect(
      asProposed(
        defaultRules(SWITZERLAND).map((r) => ({ ...r, on: false })),
        SWITZERLAND,
      ),
    ).toBe(false);
  });

  it('offers the languages of every chosen country and names every country', () => {
    expect(rule('language', SWITZERLAND_AND_SPAIN).picks).toEqual([
      'English',
      'Deutsch',
      'Español',
    ]);
    expect(failText(rule('language', SWITZERLAND_AND_SPAIN), W, SWITZERLAND_AND_SPAIN)).toBe(
      'Français or Italiano required at level B2 or above',
    );
    expect(failText(rule('country', SWITZERLAND_AND_SPAIN), W, SWITZERLAND_AND_SPAIN)).toBe(
      'the employer or the office is outside Switzerland and Spain',
    );
    expect(
      failText(rule('country', SWITZERLAND_AND_SPAIN), ru.onboarding.rules, {
        ...SWITZERLAND_AND_SPAIN,
        countries: ['Швейцария', 'Испания'],
      }),
    ).toBe('работодатель или офис вне стран Швейцария и Испания');
  });
});
