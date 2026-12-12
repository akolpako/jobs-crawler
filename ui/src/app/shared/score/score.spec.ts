import { TestBed } from '@angular/core/testing';
import { chipText, ruleName, Score, scoreBreakdown, signed } from './score';
import { en } from '../../i18n/en';
import { CATALOGS } from '../../i18n/i18n-testing';

describe('Score', () => {
  function render(
    score: number,
    band: string,
    breakdown: string | null = null,
    tile = false,
    reach = false,
  ): HTMLElement {
    const fixture = TestBed.createComponent(Score);
    fixture.componentRef.setInput('score', score);
    fixture.componentRef.setInput('band', band);
    fixture.componentRef.setInput('breakdown', breakdown);
    fixture.componentRef.setInput('tile', tile);
    fixture.componentRef.setInput('reach', reach);
    fixture.detectChanges();
    return fixture.nativeElement.querySelector('.score');
  }

  it('shows the score in the colour of its band and says it in words', () => {
    const score = render(84, 'green');

    expect(score.textContent?.trim()).toBe('84');
    expect(score.classList).toContain('green');
    expect(score.getAttribute('aria-label')).toBe('Score 84 of 100, green');
    expect(score.title).toBe('');
    expect(score.getAttribute('aria-description')).toBeNull();
  });

  it.each([
    ['ru', 'Балл 84 из 100, группа «Зелёные»'],
    ['de', 'Punktzahl 84 von 100, Gruppe Grün'],
  ] as const)('names the band in %s', (language, label) => {
    expect(CATALOGS[language].shared.score.label(84, 'green')).toBe(label);
  });

  it('spells out the breakdown in its bubble, outside the Tab order', () => {
    const score = render(42, 'red', '−2 Ceiling = −2, 42/100');

    expect(score.classList).toContain('red');
    expect(score.getAttribute('aria-description')).toBe('−2 Ceiling = −2, 42/100');
    expect(score.getAttribute('tabindex')).toBeNull();
    expect(score.title).toBe('');
  });

  it('lets the keyboard open the breakdown on request', () => {
    const score = render(42, 'red', '−2 Ceiling = −2, 42/100', false, true);

    expect(score.getAttribute('tabindex')).toBe('0');
  });

  it('is a chip by default and a square tile on request', () => {
    expect(render(58, 'yellow').classList).not.toContain('tile');
    expect(render(58, 'yellow', null, true).classList).toContain('tile');
  });
});

describe('scoreBreakdown', () => {
  it('lists every plus and minus with its weight and the name of its rule', () => {
    const text = scoreBreakdown(
      en.shared.score,
      [
        { n: 1, text: 'Role scope: Lead or Staff', weight: 2, label: null },
        { n: 2, text: 'Stack: Java, Spring, Kafka', weight: 3, label: null },
      ],
      [{ n: 3, text: 'Commute: 3 office days', weight: -1, label: null }],
      4,
      74,
    );

    expect(text).toBe('+2 Role scope, +3 Stack, −1 Commute = 4, 74/100');
  });

  it('names a part by what the text shows when the rater found it', () => {
    const text = scoreBreakdown(
      en.shared.score,
      [
        {
          n: 1,
          text: 'Role scope: Lead or Staff',
          weight: 2,
          label: null,
          found: 'Senior with ownership',
        },
      ],
      [{ n: 3, text: 'Commute: 3 office days', weight: -1, label: null, found: null }],
      1,
      58,
    );

    expect(text).toBe('+2 Senior with ownership, −1 Commute = 1, 58/100');
  });

  it('says nothing applied without pluses and minuses', () => {
    expect(scoreBreakdown(en.shared.score, [], [], 0, 53)).toBe('nothing = 0, 53/100');
  });

  it('signs weights', () => {
    expect([signed(3), signed(0), signed(-2)]).toEqual(['+3', '0', '−2']);
  });
});

describe('ruleName', () => {
  it('is the label, or else the text up to the first colon', () => {
    expect(ruleName({ n: 1, text: 'Commute: 3 days', weight: -1, label: null })).toBe('Commute');
    expect(ruleName({ n: 1, text: 'Commute: 3 days', weight: -1, label: 'Office days' })).toBe(
      'Office days',
    );
  });
});

describe('chipText', () => {
  const rule = { n: 1, text: 'Role scope: Lead or Staff', weight: 2, label: null };

  it('is what the text shows when the rater found it', () => {
    expect(chipText(rule, 'Senior with ownership')).toBe('Senior with ownership');
  });

  it('is the name of the rule when the rater found nothing', () => {
    expect(chipText(rule, null)).toBe('Role scope');
  });

  it('is the name of the rule for an old rating without findings', () => {
    expect(chipText(rule, undefined)).toBe('Role scope');
  });
});
