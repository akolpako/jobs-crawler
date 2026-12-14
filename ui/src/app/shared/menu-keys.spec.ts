import { menuStep } from './menu-keys';

describe('menuStep', () => {
  it.each([
    ['ArrowDown', 2, 0],
    ['ArrowUp', 0, 2],
    ['Home', 2, 0],
    ['End', 0, 2],
    ['Tab', 1, null],
  ])('moves on %s from item %i to %s', (key, at, to) => {
    expect(menuStep(key, at, 3)).toBe(to);
  });
});
