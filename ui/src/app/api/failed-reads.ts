import { computed, Signal } from '@angular/core';
import type { Catalog } from '../i18n/en';
import { problemMessage } from './problem';

/** A read a screen can send again, such as an `httpResource`. */
export interface Read {
  readonly error: Signal<unknown>;
  reload(): unknown;
}

/** The reads of a screen that failed, for its problem line and its Retry. */
export interface FailedReads {
  /** The first failure in one sentence; `null` while none failed. */
  readonly message: Signal<string | null>;
  /** Sends exactly the failed reads again. */
  retry(): void;
}

/**
 * @param words the texts of the language of the interface
 * @param reads the reads the screen draws from, the one it cannot do without first
 */
export function failedReads(
  words: () => Catalog['problem'],
  reads: () => readonly Read[],
): FailedReads {
  const failed = () => reads().filter((read) => read.error() !== undefined);
  return {
    message: computed(() => {
      const [first] = failed();
      return first ? problemMessage(first.error(), words()) : null;
    }),
    retry: () => failed().forEach((read) => read.reload()),
  };
}

/** What a read of a list gave; none while it loads or after it failed, when `value` would throw. */
export function readList<T>(read: {
  hasValue(): boolean;
  value(): readonly T[] | undefined;
}): readonly T[] {
  return read.hasValue() ? (read.value() ?? []) : [];
}
