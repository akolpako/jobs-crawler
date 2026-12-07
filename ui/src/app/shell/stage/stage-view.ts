import { SourceMark, StageKey } from '../../shared/stage-picture/stage-picture';

/** One number of a stage, such as `9 waiting for the agent`; `count` is drawn bold. */
export interface StageFact {
  readonly count?: number;
  readonly text: string;
}

/**
 * The round button of a stage. `collect` and `evaluate` start, `stop` stops the built-in evaluation; `stopping` and
 * `off` are grey and inactive; `settings` is a grey link to Settings → AI, where the missing key is set.
 */
export type StageAct = 'collect' | 'evaluate' | 'stop' | 'stopping' | 'off' | 'settings';

/** The round button of a stage and what its tooltip says. */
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
  readonly facts: readonly StageFact[];
  /** What dropped out at this stage; `null` when nothing can. */
  readonly drop: string | null;
  /** The source collecting now; `null` when none or not Collect. */
  readonly source: SourceMark | null;
  /** The round button; `null` at a stage the UI does not start. */
  readonly run: StageRun | null;
  /** How a run of the stage goes or went, such as `evaluated 24 · $0.31 of $2.00`; `null` when there is nothing to say. */
  readonly state: string | null;
  /** The query of the stage screen the state line leads to, such as the skipped vacancies; plain text when absent. */
  readonly stateQuery?: Readonly<Record<string, string>>;
  /** The whole sentence behind a short state line, shown as its tooltip. */
  readonly stateTip?: string;
}

/** The tooltip of a stage: the problem and the numbers. */
export function stageTip(stage: StageView): string {
  const facts = stage.facts.map((fact) =>
    fact.count === undefined ? fact.text : `${fact.count} ${fact.text}`,
  );
  return [stage.problem ?? stage.stateTip ?? stage.state, ...facts]
    .filter((part): part is string => !!part)
    .join('; ');
}
