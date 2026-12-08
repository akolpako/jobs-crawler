import { hit, starInside, titleParts, verdict } from './title-match';

describe('title match', () => {
  it('finds a required word anywhere and a stop word only whole', () => {
    expect(hit('java', 'Senior JavaScript Developer', false)?.length).toBe(4);
    expect(hit('intern', 'International Sales', true)).toBeNull();
    expect(hit('intern', 'Software Intern', true)).toEqual({ word: 'intern', start: 9, length: 6 });
  });

  it('reads a star at the end as a word that starts with it, and nothing with a star inside', () => {
    expect(hit('praktik*', 'Praktikum Informatik', true)?.length).toBe(9);
    expect(hit('pr*ktikum', 'Praktikum', false)).toBeNull();
    expect(starInside('pr*ktikum')).toBe(true);
    expect(starInside('praktik*')).toBe(false);
  });

  it('drops a title with a stop word even when a required word is there, and marks both', () => {
    const v = verdict('Junior Java Developer', ['developer'], ['junior']);

    expect(titleParts(v)).toEqual([
      { text: 'Junior', mark: 'no' },
      { text: ' Java ', mark: '' },
      { text: 'Developer', mark: 'yes' },
    ]);
  });
});
