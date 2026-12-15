import { DestroyRef, effect, inject, Injector, untracked } from '@angular/core';

/**
 * In an injection context: gives a wait that resolves once `read` gives something else than at the call, or the owner
 * is gone. A write awaits it after its answer, so its control stays busy until the screen shows what the server holds
 * now; a press on the old state would be refused as if another tab had changed it. Call it before asking for the read.
 */
export function injectNextChange(): (read: () => unknown) => Promise<void> {
  const injector = inject(Injector);
  const owner = inject(DestroyRef);
  return (read) => {
    if (owner.destroyed) return Promise.resolve();
    const before = untracked(read);
    return new Promise((resolve) => {
      const done = () => {
        watch.destroy();
        forget();
        resolve();
      };
      const watch = effect(
        () => {
          if (read() !== before) untracked(done);
        },
        { injector },
      );
      const forget = owner.onDestroy(done);
    });
  };
}
