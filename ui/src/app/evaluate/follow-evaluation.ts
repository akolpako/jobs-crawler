import { effect, inject, untracked } from '@angular/core';
import { PipelineStore } from '../pipeline/pipeline-store';

/** A list that can read itself again, keeping what it shows while it does. */
interface Reloadable {
  hasValue(): boolean;
  reload(): boolean;
}

/**
 * Reads the list again whenever the pipeline shows the evaluation decided something since it was read: a built-in
 * run or the agent working while the list is open. Call it in an injection context.
 */
export function followEvaluation(list: Reloadable): void {
  const pipeline = inject(PipelineStore);
  let seen: string | null = null;
  effect(() => {
    const evaluated = pipeline.evaluated();
    untracked(() => {
      const before = seen;
      seen = evaluated;
      if (before !== null && evaluated !== before && list.hasValue()) list.reload();
    });
  });
}
