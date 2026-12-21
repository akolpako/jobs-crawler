import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { ru } from '../i18n/ru';
import { markHint, reasonLabel, systemFlagLabel } from './mark-words';

const MARKS = en.shared.marks;

describe('systemFlagLabel', () => {
  it('takes the words of a known flag from the catalog', () => {
    expect(
      systemFlagLabel(
        { ...MARKS, system: { quote_not_found: 'Cite missing' } },
        'quote_not_found',
        'Server words',
      ),
    ).toBe('Cite missing');
  });

  it.each([
    [en, 'Place is in an allowed country'],
    [de, 'Ort liegt in einem erlaubten Land'],
    [ru, 'Место в разрешённой стране'],
  ])('labels a reject refused for a place in an allowed country', (catalog, label) => {
    expect(systemFlagLabel(catalog.shared.marks, 'place_in_allowed_country', 'Server words')).toBe(
      label,
    );
  });

  it("keeps the server's label of a flag the catalog does not know", () => {
    expect(systemFlagLabel(MARKS, 'new_flag', 'Flag of a newer server')).toBe(
      'Flag of a newer server',
    );
  });
});

describe('reasonLabel', () => {
  it('takes the reason other from the catalog', () => {
    expect(
      reasonLabel({ ...MARKS, other: 'Something else' }, { key: 'other', label: 'Other' }),
    ).toBe('Something else');
  });

  it('keeps the own words of the user given with other', () => {
    expect(
      reasonLabel({ ...MARKS, other: 'Something else' }, { key: 'other', label: 'Too far away' }),
    ).toBe('Too far away');
  });

  it('keeps the label of the criteria for the other reasons', () => {
    expect(reasonLabel(MARKS, { key: 'language', label: 'Language' })).toBe('Language');
  });
});

describe('markHint', () => {
  it("explains other as the agent's own words, a rule by its unclear text, a rule gone by the catalog", () => {
    expect([
      markHint(MARKS, 'other', null),
      markHint(MARKS, 'language', 'German text'),
      markHint(MARKS, 'office', null),
    ]).toEqual([MARKS.otherHint, 'German text', MARKS.goneRuleHint]);
  });
});
