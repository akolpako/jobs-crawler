import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { HelpState } from './help-state';

describe('HelpState', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => vi.restoreAllMocks());

  it('keeps everything folded in a new browser', () => {
    const help = TestBed.inject(HelpState);

    expect(help.openHints()).toEqual([]);
    expect(help.keysShown()).toBe(false);
  });

  it('folds what the older versions kept open', () => {
    localStorage.setItem('jobs.hints.collapsed', '[]');
    localStorage.setItem('jobs.keyHints.hidden', 'false');

    const help = TestBed.inject(HelpState);

    expect(help.openHints()).toEqual([]);
    expect(help.keysShown()).toBe(false);
  });

  it('reads what the user opened before', () => {
    localStorage.setItem('jobs.hints.open', '["review","prepare"]');
    localStorage.setItem('jobs.keyHints.shown', 'true');

    const help = TestBed.inject(HelpState);

    expect(help.openHints()).toEqual(['review', 'prepare']);
    expect(help.keysShown()).toBe(true);
  });

  it('ignores a stored value it cannot read', () => {
    localStorage.setItem('jobs.hints.open', '{not json');

    expect(TestBed.inject(HelpState).openHints()).toEqual([]);
  });

  it('remembers each hint on its own and the strip', () => {
    const help = TestBed.inject(HelpState);

    help.setHintOpen('review', true);
    help.setHintOpen('evaluate', true);
    help.setHintOpen('review', false);
    help.keysShown.set(true);
    TestBed.tick();

    expect(localStorage.getItem('jobs.hints.open')).toBe('["evaluate"]');
    expect(localStorage.getItem('jobs.keyHints.shown')).toBe('true');
  });

  it('works for the visit when the storage is blocked', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    const help = TestBed.inject(HelpState);

    help.setHintOpen('review', true);
    TestBed.tick();

    expect(help.openHints()).toEqual(['review']);
    expect(help.keysShown()).toBe(false);
  });
});
