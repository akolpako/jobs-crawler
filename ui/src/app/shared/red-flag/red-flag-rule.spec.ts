import { de } from '../../i18n/de';
import { en } from '../../i18n/en';
import { ru } from '../../i18n/ru';
import { minusHint, RED_FLAG_LABELS } from './red-flag-rule';

describe('minusHint', () => {
  const flags = [
    { fact: 'Cut 60 jobs.', source: 'https://news.example/cut', date: '2026-03' },
    { fact: 'Lost its main client.', source: 'https://news.example/client', date: '2026-05' },
  ];
  const redFlagMinus = {
    n: 6,
    text: 'Red flags of the company: layoffs or losses',
    weight: -2,
    label: 'Warnsignal der Firma',
  };

  it('knows the label Onboarding writes in each language', () => {
    expect(RED_FLAG_LABELS).toEqual([
      en.onboarding.points.redFlagLabel,
      ru.onboarding.points.redFlagLabel,
      de.onboarding.points.redFlagLabel,
      'Warnzeichen der Firma',
    ]);
  });

  it('says the red flags of the company for the minus of the company red flag', () => {
    expect(minusHint(redFlagMinus, flags, 'Company red flag')).toBe(
      'Company red flag: Cut 60 jobs. Lost its main client.',
    );
  });

  it('quotes the rule of the company red flag when the company has no red flag', () => {
    expect(minusHint(redFlagMinus, [], 'Company red flag')).toBe(
      'Red flags of the company: layoffs or losses',
    );
  });

  it('quotes any other minus as the user wrote it', () => {
    const commute = { n: 7, text: 'Commute: 3 office days far from home', weight: -1, label: null };

    expect(minusHint(commute, flags, 'Company red flag')).toBe(
      'Commute: 3 office days far from home',
    );
  });
});
