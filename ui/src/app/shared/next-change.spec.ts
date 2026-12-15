import {
  createEnvironmentInjector,
  EnvironmentInjector,
  runInInjectionContext,
  signal,
} from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { injectNextChange } from './next-change';

describe('injectNextChange', () => {
  function ownedWait() {
    const owner = createEnvironmentInjector([], TestBed.inject(EnvironmentInjector));
    return { owner, nextChange: runInInjectionContext(owner, injectNextChange) };
  }

  function watch(wait: Promise<void>) {
    const seen = { done: false };
    void wait.then(() => (seen.done = true));
    return seen;
  }

  async function settle(): Promise<void> {
    TestBed.tick();
    await new Promise((resolve) => setTimeout(resolve));
  }

  it('resolves on the next value, not on the one it was called with', async () => {
    const value = signal('old');
    const seen = watch(ownedWait().nextChange(value));
    await settle();

    expect(seen.done).toBe(false);
    value.set('new');
    await settle();
    expect(seen.done).toBe(true);
  });

  it('resolves when its owner goes, and at once when it is gone', async () => {
    const { owner, nextChange } = ownedWait();
    const seen = watch(nextChange(signal('same')));
    await settle();

    owner.destroy();
    await settle();

    expect(seen.done).toBe(true);
    await expect(nextChange(signal('same'))).resolves.toBeUndefined();
  });
});
