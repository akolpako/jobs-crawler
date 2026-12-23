import { SourceMark, StageKey } from '../../shared/stage-picture/stage-picture';

/**
 * The round button of a stage. `collect` and `evaluate` start, `stop` stops the built-in evaluation; `stopping` and
 * `off` are grey and inactive; `settings` is a grey link to Settings → AI, where the missing key is set.
 */
export type StageAct =
  'collect' | 'stop-collect' | 'evaluate' | 'stop' | 'stopping' | 'off' | 'settings';

/** The round button of a stage and what its bubble says. */
export interface StageRun {
  readonly act: StageAct;
  readonly tip: string;
}

/** What a stage of the pipeline shows in the strip and on the Digest. */
export interface StageView {
  readonly key: StageKey;
  readonly name: string;
  /** The stage screen. */
  readonly link: string;
  readonly running: boolean;
  /** What went wrong, such as `LinkedIn blocked`; `null` without a problem. */
  readonly problem: string | null;
  readonly waitingForUser: number;
  /** `null` at a stage the agent has no part in. */
  readonly waitingForAgent: number | null;
  /**
   * What the bubble of the stage says after its problem or the state of its run, such as `128 not loaded yet`; parts
   * with nothing in them are left out.
   */
  readonly details: readonly string[];
  /** The source collecting now; `null` when none or not Collect. */
  readonly source: SourceMark | null;
  /** The round button; `null` at a stage the UI does not start. */
  readonly run: StageRun | null;
  /** How a run of the stage goes or went, such as `evaluated 24 · $0.31 of $2.00`; `null` when there is nothing to say. */
  readonly state: string | null;
  /** The whole sentence behind a short state line, said in the bubble instead of it. */
  readonly stateTip?: string;
}

/** What the bubble of a stage says after its name: the problem or the state of its run, then the details. */
export function stageTip(stage: StageView): string {
  return [stage.problem ?? stage.stateTip ?? stage.state, ...stage.details]
    .filter((part): part is string => !!part)
    .join('; ');
}
