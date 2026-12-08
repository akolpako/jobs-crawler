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
  ruleMessage,
  shownGap,
} from './hard-rules';

const W = en.onboarding.rules;

function rule(key: string): HardRule {
  return defaultRules().find((r) => r.key === key)!;
}

describe('hard rules', () => {
  it('builds the lines of Level and Languages from the choice, in the language of the catalog', () => {
    expect(failText(rule('level'), W)).toBe('Junior, Mid, internships');
    expect(failText(rule('level'), ru.onboarding.rules)).toBe('Junior, Mid, стажировки');
    expect(failText(rule('language'), W)).toBe(
      'Français or Italiano required at level B2 or above',
    );
    expect(flagText(rule('language'), W)).toContain('Français or Italiano');
    expect(
      failText({ ...rule('language'), picks: ['English', 'Deutsch', 'Français', 'Italiano'] }, W),
    ).toBe('');
  });

  it('keeps the default texts until the user writes their own', () => {
    expect(failText(rule('country'), W)).toBe(W.fails.country);
    expect(flagText(rule('office'), W)).toBe(W.flags.office);
    expect(failText({ ...rule('domain'), fail: 'defence' }, W)).toBe(
      'the main business of the company: defence',
    );
  });

  it('blocks Role on without its text', () => {
    const rules = defaultRules().map((r) => (r.key === 'role' ? { ...r, on: true } : r));

    expect(firstGap(rules, W)?.rule.key).toBe('role');
    expect(ruleMessage(rules, 6, W)).toBe(W.lacks.writeOrOff);
    expect(shownGap(rules, 6, W)).toBe(true);
  });

  it('shows what an own rule lacks only once the user left it', () => {
    const rules = [...defaultRules(), ownRule('Own rule')];

    expect(firstGap(rules, W)?.gap).toBe('fail');
    expect(shownGap(rules, 8, W)).toBe(false);
    expect(ruleMessage(rules, 8, W)).toBe(W.lacks.fail);
    expect(shownGap([...defaultRules(), { ...ownRule('Own rule'), touched: true }], 8, W)).toBe(
      true,
    );
  });

  it('refuses an own rule with the name of another rule or without a name', () => {
    const twice = [...defaultRules(), { ...ownRule('office'), fail: 'travel' }];
    const nameless = [...defaultRules(), { ...ownRule(' '), fail: 'travel' }];

    expect(firstGap(twice, W)?.gap).toBe('twice');
    expect(firstGap(nameless, W)?.gap).toBe('name');
  });

  it('is as proposed until a rule changes, whatever is open', () => {
    expect(asProposed(defaultRules().map((r) => ({ ...r, open: true })))).toBe(true);
    expect(asProposed(defaultRules().map((r) => ({ ...r, on: false })))).toBe(false);
  });
});
