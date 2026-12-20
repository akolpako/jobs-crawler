import { linkedSignal, Signal } from '@angular/core';

/**
 * What a read last answered. It stays while the read is sent again and after that failed, when the read's own `value`
 * would throw or give its default.
 *
 * @returns `undefined` before the first answer
 */
export function lastAnswer<T>(read: {
  hasValue(): boolean;
  readonly isLoading: Signal<boolean>;
  readonly value: Signal<T>;
}): Signal<T | undefined> {
  return linkedSignal<{ answer: T | undefined }, T | undefined>({
    source: () => ({ answer: !read.isLoading() && read.hasValue() ? read.value() : undefined }),
    computation: ({ answer }, previous) => answer ?? previous?.value,
  });
}
