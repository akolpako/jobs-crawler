import { ignoredKey } from './keys';

describe('ignoredKey', () => {
  afterEach(() => document.body.replaceChildren());

  function keyOn(target: HTMLElement, init: KeyboardEventInit = {}): KeyboardEvent {
    document.body.append(target.closest('dialog') ?? target);
    let seen: KeyboardEvent | null = null;
    target.addEventListener('keydown', (event) => (seen = event));
    target.dispatchEvent(new KeyboardEvent('keydown', { key: 's', bubbles: true, ...init }));
    return seen!;
  }

  function insideDialog(open: boolean): HTMLElement {
    const dialog = document.createElement('dialog');
    if (open) dialog.setAttribute('open', '');
    const button = document.createElement('button');
    dialog.append(button);
    return button;
  }

  it('leaves a key on the page to the screen', () => {
    expect(ignoredKey(keyOn(document.createElement('button')))).toBe(false);
  });

  it('ignores keys in a field and with a modifier', () => {
    expect(ignoredKey(keyOn(document.createElement('input')))).toBe(true);
    expect(ignoredKey(keyOn(document.createElement('button'), { metaKey: true }))).toBe(true);
  });

  it('ignores keys inside an open question', () => {
    expect(ignoredKey(keyOn(insideDialog(true)))).toBe(true);
    expect(ignoredKey(keyOn(insideDialog(false)))).toBe(false);
  });
});
