import { SourceMark, StageKey } from '../../shared/stage-picture/stage-picture';

/** One number of a stage, such as `9 waiting for the agent`; `count` is drawn bold. */
export interface StageFact {
  readonly count?: number;
  readonly text: string;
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
  readonly facts: readonly StageFact[];
  /** What dropped out at this stage; `null` when nothing can. */
  readonly drop: string | null;
  /** The source collecting now; `null` when none or not Collect. */
  readonly source: SourceMark | null;
  /** Only Collect is started from the UI. */
  readonly startable: boolean;
}

/** The tooltip of a stage: the problem and the numbers. */
export function stageTip(stage: StageView): string {
  const facts = stage.facts.map((fact) =>
    fact.count === undefined ? fact.text : `${fact.count} ${fact.text}`,
  );
  return [stage.problem, ...facts].filter((part): part is string => !!part).join('; ');
}
