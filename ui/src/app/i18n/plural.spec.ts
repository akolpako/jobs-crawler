import { plural } from './plural';

describe('plural', () => {
  const PLACES = { one: 'место', few: 'места', many: 'мест', other: 'места' };

  it.each([
    [1, 'место'],
    [2, 'места'],
    [5, 'мест'],
    [11, 'мест'],
    [21, 'место'],
  ])('takes the Russian form of %i', (n, form) => {
    expect(plural('ru', n, PLACES)).toBe(form);
  });

  it.each([
    [1, 'place'],
    [2, 'places'],
  ])('takes the English form of %i', (n, form) => {
    expect(plural('en', n, { one: 'place', other: 'places' })).toBe(form);
  });

  it('falls back to the other form when a form is missing', () => {
    expect(plural('ru', 5, { other: 'мест' })).toBe('мест');
  });
});
