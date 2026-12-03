import { currentOf, listAction } from './list-keys';

function key(name: string, init: KeyboardEventInit = {}): KeyboardEvent {
  return new KeyboardEvent('keydown', { key: name, ...init });
}

describe('currentOf', () => {
  it('keeps a selection the list has and falls back to the first row', () => {
    expect(currentOf(['a', 'b'], 'b')).toBe('b');
    expect(currentOf(['a', 'b'], 'z')).toBe('a');
    expect(currentOf(['a', 'b'], null)).toBe('a');
    expect(currentOf([], 'a')).toBeNull();
  });
});

describe('listAction', () => {
  const ids = ['a', 'b', 'c'];

  it('moves with j and k and stops at the ends', () => {
    expect(listAction(key('j'), ids, 'a', true)).toEqual({ kind: 'select', id: 'b' });
    expect(listAction(key('j'), ids, 'c', true)).toEqual({ kind: 'select', id: 'c' });
    expect(listAction(key('k'), ids, 'b', true)).toEqual({ kind: 'select', id: 'a' });
    expect(listAction(key('k'), ids, 'a', true)).toEqual({ kind: 'select', id: 'a' });
  });

  it('opens with o only where opening is allowed', () => {
    expect(listAction(key('o'), ids, 'b', true)).toEqual({ kind: 'open', id: 'b' });
    expect(listAction(key('o'), ids, 'b', false)).toBeNull();
  });

  it('ignores other keys, modifiers, fields and an empty list', () => {
    expect(listAction(key('x'), ids, 'a', true)).toBeNull();
    expect(listAction(key('j', { ctrlKey: true }), ids, 'a', true)).toBeNull();
    const input = document.createElement('input');
    const typed = key('j');
    Object.defineProperty(typed, 'target', { value: input });
    expect(listAction(typed, ids, 'a', true)).toBeNull();
    expect(listAction(key('j'), [], null, true)).toBeNull();
  });
});
