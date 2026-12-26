import { HttpErrorResponse } from '@angular/common/http';
import { computed, effect, inject, Service, signal, untracked } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { collectQuestionNow, collectRequest } from '../collect/collect-question';
import { Formats, I18n } from '../i18n/i18n';
import { Confirmation } from '../shared/confirm/confirmation';
import { injectNextChange } from '../shared/next-change';
import { Writes } from '../shared/writes';
import { StageAct } from '../shell/stage/stage-view';
import { builtInQuestion } from './built-in-question';
import { emptyStages, stageViews } from './stage-views';

/** How often the strip reads the pipeline again while a stage works. */
export const PIPELINE_RUNNING_POLL_MS = 2000;
/** How often it reads it again otherwise, to see the agent's work in the chat. */
export const PIPELINE_IDLE_POLL_MS = 30000;

/**
 * The pipeline for the strip, which every stage screen shows; and starting a collection from its play button.
 * Screens that start a collection themselves do it in `write` and call `collected`; screens that list runs watch `started`.
 */
@Service()
export class PipelineStore {
  private readonly api = inject(JobsApi);
  private readonly confirmation = inject(Confirmation);
  private readonly i18n = inject(I18n);
  private readonly writes = inject(Writes);
  private readonly nextChange = injectNextChange();
  private readonly resource = this.api.pipeline();

  /** The pipeline as read; `null` until the first answer. */
  readonly value = computed(() => (this.resource.hasValue() ? this.resource.value() : null));
  /** Why the last read failed; `undefined` while it has not. */
  readonly failure = computed(() => this.resource.error());
  /** Before the first answer, a failure aside. */
  readonly loading = computed(
    () => !this.resource.hasValue() && this.resource.status() !== 'error',
  );

  readonly stages = computed(() => {
    const words = this.i18n.t().pipeline;
    const formats = this.i18n.formats();
    return this.resource.hasValue()
      ? stageViews(
          this.resource.value(),
          (at) => formats.dateTime(at),
          words,
          (at) => endedToday(at, formats),
        )
      : emptyStages(words);
  });
  readonly working = computed(() => this.stages().some((stage) => stage.running));
  /** The places that wait for the user in Settings: spellings the agent could not mark and look-alike places. */
  readonly placesWaiting = computed(() => {
    const places = this.value()?.attention.find((item) => item.kind === 'places_waiting');
    return (places?.unrecognisedPlaces ?? 0) + (places?.duplicatePlaces ?? 0);
  });

  /** The proposals to change the rules that wait for the user's answer in Settings. */
  readonly proposalsWaiting = computed(
    () => this.value()?.attention.find((item) => item.kind === 'proposals_waiting')?.waiting ?? 0,
  );

  /**
   * What the evaluation has decided so far, as one key: it changes when a run, the built-in one or the agent's,
   * filters, rates or takes vacancies, so the lists of Evaluate read themselves again. `null` until the first answer.
   */
  readonly evaluated = computed(() => {
    const evaluate = this.value()?.evaluate;
    if (!evaluate) return null;
    return [
      evaluate.filtered,
      evaluate.rated,
      evaluate.waitingForFilter,
      evaluate.waitingForRating,
      evaluate.waitingForAgent,
    ].join(' ');
  });

  /**
   * The acts whose stage is being started or stopped. Every control of a stage, the strip's button and the one of a
   * problem row, is busy while its act is here.
   */
  readonly busyActs = computed<readonly StageAct[]>(() => [
    ...(this.writes.has(stageKey('collect')) ? (['collect'] as const) : []),
    ...(this.writes.has(stageKey('stop-collect')) ? (['stop-collect'] as const) : []),
    ...(this.writes.has(stageKey('evaluate')) ? (['evaluate', 'stop'] as const) : []),
  ]);
  /** Grows with every answer to the read of the pipeline, a failure included. */
  private readonly answers = signal(0);
  /** Why the last start from the strip did not happen, kept as the error so its text follows the language. */
  private readonly startFailure = signal<{
    readonly error: unknown;
    readonly what: 'collect' | 'stop-collect' | 'evaluate' | 'stop';
  } | null>(null);
  /** Why the last start from the strip did not happen; `null` after a good one. */
  readonly startError = computed(() => {
    const failure = this.startFailure();
    if (!failure) return null;
    const t = this.i18n.t();
    if (failure.what === 'stop-collect') {
      return `${t.evaluate.runs.stopFailed} ${problemMessage(failure.error, t.problem)}`;
    }
    if (!(failure.error instanceof HttpErrorResponse) || failure.error.status !== 409) {
      return problemMessage(failure.error, t.problem);
    }
    if (failure.what === 'collect') return t.pipeline.alreadyRunning;
    return failure.what === 'evaluate' && isRunRunning(failure.error)
      ? t.pipeline.evaluationRunning
      : problemMessage(failure.error, t.problem);
  });
  /** Grows with every collection started or asked to stop from the UI. */
  readonly started = signal(0);

  constructor() {
    effect((onCleanup) => {
      if (this.resource.isLoading()) return; // the next read is planned after each answer, good or bad
      untracked(() => this.answers.update((n) => n + 1));
      const timer = setTimeout(
        () => this.resource.reload(),
        this.working() ? PIPELINE_RUNNING_POLL_MS : PIPELINE_IDLE_POLL_MS,
      );
      onCleanup(() => clearTimeout(timer));
    });
  }

  /**
   * The button of a stage or of a problem row: start or stop a collection or the built-in evaluation.
   *
   * @param screen reads again what else shows the button, and resolves once that is shown
   */
  async act(act: StageAct, screen?: ScreenRead): Promise<void> {
    switch (act) {
      case 'collect':
        return this.start(screen);
      case 'stop-collect':
        return this.stopCollection(screen);
      case 'evaluate':
        return this.startEvaluation(screen);
      case 'stop':
        return this.stopEvaluation(undefined, screen);
      case 'stopping':
      case 'off':
      case 'settings':
        return;
    }
  }

  /**
   * One start or stop of a stage at a time; another one of the same stage does nothing meanwhile. The stage stays busy
   * until the pipeline and `screen` show what the server holds now, as a press on the old state would be refused.
   *
   * @param send asks the user where it must and sends the request; `false` when it sent none
   */
  write(stage: WriteTarget, send: () => Promise<boolean>, screen?: ScreenRead): Promise<void> {
    return this.writes.run(stageKey(stage), async () => {
      if (!(await send())) return;
      await Promise.all([screen?.(), this.readAgain()]);
    });
  }

  /** Starts the built-in evaluation once the user agreed to its limits and to the texts going to the provider. */
  startEvaluation(screen?: ScreenRead): Promise<void> {
    return this.write('evaluate', () => this.askAndEvaluate(), screen);
  }

  private async askAndEvaluate(): Promise<boolean> {
    this.startFailure.set(null);
    try {
      const [plan, options] = await Promise.all([
        this.api.readModelPlan().catch(() => null),
        this.api.readModelOptions().catch(() => null),
      ]);
      const evaluate = this.value()?.evaluate;
      const question = builtInQuestion(this.i18n.t(), plan, options, {
        filter: evaluate?.waitingForFilter ?? 0,
        rating: evaluate?.waitingForRating ?? 0,
      });
      if (!(await this.confirmation.ask(question))) {
        this.reload();
        return false;
      }
      await this.api.startBuiltIn();
    } catch (error) {
      this.startFailure.set({ error, what: 'evaluate' });
    }
    return true;
  }

  /** Asks the built-in run to stop; the strip shows it stopping until the call under way ends. */
  async stopEvaluation(
    runId: string | null | undefined = this.value()?.evaluate.builtIn.runId,
    screen?: ScreenRead,
  ): Promise<void> {
    if (!runId) return;
    await this.write('evaluate', () => this.sendStop(runId), screen);
  }

  private async sendStop(runId: string): Promise<boolean> {
    this.startFailure.set(null);
    try {
      await this.api.stopBuiltIn(runId);
    } catch (error) {
      this.startFailure.set({ error, what: 'stop' });
    }
    return true;
  }

  /** Asks the running collection to stop; it shows as stopping until the requests under way end. */
  async stopCollection(screen?: ScreenRead): Promise<void> {
    const launchId = this.value()?.collect.launchId;
    if (!launchId) return;
    await this.write('stop-collect', () => this.sendCollectionStop(launchId), screen);
  }

  private async sendCollectionStop(launchId: string): Promise<boolean> {
    this.startFailure.set(null);
    try {
      await this.api.stopLaunch(launchId);
    } catch (error) {
      this.startFailure.set({ error, what: 'stop-collect' });
    }
    this.collected(); // the lists of starts read themselves again, also after a refusal
    return true;
  }

  /** Collects every enabled source once the user agreed to the requests it sends. */
  start(screen?: ScreenRead): Promise<void> {
    return this.write('collect', () => this.askAndCollect(), screen);
  }

  private async askAndCollect(): Promise<boolean> {
    this.startFailure.set(null);
    const ask = { source: null, dryRun: false };
    const words = { t: this.i18n.t(), f: this.i18n.formats() };
    const question = await collectQuestionNow(words, this.api, ask);
    if (!(await this.confirmation.ask(question))) return false;
    try {
      await this.api.startCollection(collectRequest(ask, question));
    } catch (error) {
      this.startFailure.set({ error, what: 'collect' });
    }
    this.collected();
    return true;
  }

  /** Tells the screens that list runs that a collection was started or asked to stop. */
  collected(): void {
    this.started.update((n) => n + 1);
  }

  /** Reads the pipeline again after the user changed a vacancy, so the counts of the strip follow. */
  reload(): void {
    this.resource.reload();
  }

  /** Reads the pipeline after a write, and resolves once an answer asked after that write is shown. */
  async readAgain(): Promise<void> {
    // A read under way was asked before the write: its answer does not count.
    if (this.resource.isLoading()) await this.nextChange(this.answers);
    const answered = this.nextChange(this.answers);
    this.reload();
    await answered;
  }
}

/** Reads a part of a screen again; resolves once the answer is shown. */
export type ScreenRead = () => Promise<unknown>;

/** What one write at a time goes to. A stop has its own, so it can be sent while a start still reads. */
type WriteTarget = 'collect' | 'stop-collect' | 'evaluate';

function stageKey(stage: WriteTarget): string {
  return `run:${stage}`;
}

/** A 409 of a start that names the runs under way, as opposed to one that says nothing waits. */
function isRunRunning(error: HttpErrorResponse): boolean {
  const body: unknown = error.error;
  return typeof body === 'object' && body !== null && 'runIds' in body;
}

/** The time of `at` when it was today here; `null` for an earlier day. */
function endedToday(at: string, formats: Formats, now: Date = new Date()): string | null {
  const ended = new Date(at);
  return ended.toDateString() === now.toDateString() ? formats.time(ended) : null;
}
