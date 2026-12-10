import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { HelpState } from './help-state';

describe('HelpState', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => vi.restoreAllMocks());

  it('keeps everything open in a new browser', () => {
    const help = TestBed.inject(HelpState);

    expect(help.collapsedHints()).toEqual([]);
    expect(help.keysHidden()).toBe(false);
  });

  it('reads what the user folded before', () => {
    localStorage.setItem('jobs.hints.collapsed', '["review","prepare"]');
    localStorage.setItem('jobs.keyHints.hidden', 'true');

    const help = TestBed.inject(HelpState);

    expect(help.collapsedHints()).toEqual(['review', 'prepare']);
    expect(help.keysHidden()).toBe(true);
  });

  it('ignores a stored value it cannot read', () => {
    localStorage.setItem('jobs.hints.collapsed', '{not json');

    expect(TestBed.inject(HelpState).collapsedHints()).toEqual([]);
  });

  it('remembers each hint on its own and the strip', () => {
    const help = TestBed.inject(HelpState);

    help.setHintCollapsed('review', true);
    help.setHintCollapsed('evaluate', true);
    help.setHintCollapsed('review', false);
    help.keysHidden.set(true);
    TestBed.tick();

    expect(localStorage.getItem('jobs.hints.collapsed')).toBe('["evaluate"]');
    expect(localStorage.getItem('jobs.keyHints.hidden')).toBe('true');
  });

  it('works for the visit when the storage is blocked', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    const help = TestBed.inject(HelpState);

    help.setHintCollapsed('review', true);
    TestBed.tick();

    expect(help.collapsedHints()).toEqual(['review']);
    expect(help.keysHidden()).toBe(false);
  });
});
