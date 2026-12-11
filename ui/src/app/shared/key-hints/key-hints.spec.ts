import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HelpState } from '../help/help-state';
import { KeyHints } from './key-hints';

describe('KeyHints', () => {
  beforeEach(() => localStorage.clear());

  function render(): ComponentFixture<KeyHints> {
    const fixture = TestBed.createComponent(KeyHints);
    fixture.componentRef.setInput('hints', [
      { keys: ['j', 'k'], label: 'move' },
      { keys: ['s'], label: 'shortlist' },
    ]);
    fixture.autoDetectChanges();
    document.body.append(fixture.nativeElement);
    return fixture;
  }

  function press(key: string, target: EventTarget = document.body): KeyboardEvent {
    const event = new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true });
    target.dispatchEvent(event);
    TestBed.tick();
    return event;
  }

  function element(fixture: ComponentFixture<KeyHints>): HTMLElement {
    return fixture.nativeElement;
  }

  function open(fixture: ComponentFixture<KeyHints>): void {
    TestBed.inject(HelpState).keysShown.set(true);
    TestBed.tick();
    fixture.detectChanges();
  }

  it('starts folded into a Keys button in a new browser', () => {
    const fixture = render();
    const show = element(fixture).querySelector<HTMLButtonElement>('.show');

    expect(element(fixture).querySelector('.keys')).toBeNull();
    expect(show?.textContent?.trim()).toBe('Keys ?');
    expect(show?.getAttribute('aria-expanded')).toBe('false');
    expect(show?.getAttribute('aria-controls')).toBe('key-strip');
  });

  it('shows each key with what it does, then how to hide them', () => {
    const fixture = render();
    open(fixture);
    const spans = [...element(fixture).querySelectorAll('span')] as HTMLElement[];

    expect(spans.map((span) => span.textContent?.trim())).toEqual([
      'jk move',
      's shortlist',
      '? hide',
    ]);
    expect(spans[0].querySelectorAll('kbd')).toHaveLength(2);
    expect(element(fixture).querySelector('.hide')?.getAttribute('aria-label')).toBe(
      'Hide key hints',
    );
  });

  it('opens from the Keys button and folds back to it', async () => {
    const fixture = render();
    const show = element(fixture).querySelector<HTMLButtonElement>('.show');
    const focused = vi.spyOn(HTMLElement.prototype, 'focus');

    show?.click();
    TestBed.tick();
    await fixture.whenStable();

    expect(element(fixture).querySelector('#key-strip')).not.toBeNull();
    expect(focused.mock.contexts.at(-1)).toBe(element(fixture).querySelector('.hide'));
    expect(localStorage.getItem('jobs.keyHints.shown')).toBe('true');

    element(fixture).querySelector<HTMLButtonElement>('.hide')?.click();
    TestBed.tick();
    await fixture.whenStable();

    expect(element(fixture).querySelector('.keys')).toBeNull();
    expect(focused.mock.contexts.at(-1)).toBe(element(fixture).querySelector('.show'));
    expect(TestBed.inject(HelpState).keysShown()).toBe(false);
    focused.mockRestore();
  });

  it('toggles with ? and leaves the focus where it was', () => {
    const fixture = render();
    const outside = document.createElement('button');
    document.body.append(outside);
    outside.focus();

    const event = press('?');

    expect(event.defaultPrevented).toBe(true);
    expect(element(fixture).querySelector('.keys')).not.toBeNull();
    expect(document.activeElement).toBe(outside);

    press('?');

    expect(element(fixture).querySelector('.keys')).toBeNull();
    outside.remove();
  });

  it('leaves ? typed into a field to the field', () => {
    const fixture = render();
    const field = document.createElement('input');
    document.body.append(field);

    const event = press('?', field);

    expect(event.defaultPrevented).toBe(false);
    expect(element(fixture).querySelector('.keys')).toBeNull();
    field.remove();
  });
});
