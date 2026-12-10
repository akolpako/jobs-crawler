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

  it('shows each key with what it does, then how to hide them', () => {
    const fixture = render();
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

  it('folds to a Keys button that brings the strip back', async () => {
    const fixture = render();

    element(fixture).querySelector<HTMLButtonElement>('.hide')?.click();
    await fixture.whenStable();
    const show = element(fixture).querySelector<HTMLButtonElement>('.show');

    expect(element(fixture).querySelector('.keys')).toBeNull();
    expect(show?.getAttribute('aria-expanded')).toBe('false');
    expect(show?.textContent?.trim()).toBe('Keys ?');
    expect(document.activeElement).toBe(show);
    expect(localStorage.getItem('jobs.keyHints.hidden')).toBe('true');

    show?.click();
    await fixture.whenStable();

    expect(element(fixture).querySelector('.keys')).not.toBeNull();
    expect(document.activeElement).toBe(element(fixture).querySelector('.hide'));
    expect(TestBed.inject(HelpState).keysHidden()).toBe(false);
  });

  it('toggles with ? and leaves the focus where it was', () => {
    const fixture = render();
    const outside = document.createElement('button');
    document.body.append(outside);
    outside.focus();

    const event = press('?');

    expect(event.defaultPrevented).toBe(true);
    expect(element(fixture).querySelector('.keys')).toBeNull();
    expect(document.activeElement).toBe(outside);

    press('?');

    expect(element(fixture).querySelector('.keys')).not.toBeNull();
    outside.remove();
  });

  it('leaves ? typed into a field to the field', () => {
    const fixture = render();
    const field = document.createElement('input');
    document.body.append(field);

    const event = press('?', field);

    expect(event.defaultPrevented).toBe(false);
    expect(element(fixture).querySelector('.keys')).not.toBeNull();
    field.remove();
  });

  it('starts folded when the user hid it before', () => {
    TestBed.inject(HelpState).keysHidden.set(true);

    const fixture = render();

    expect(element(fixture).querySelector('.show')).not.toBeNull();
  });
});
