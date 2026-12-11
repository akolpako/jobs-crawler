import { HttpErrorResponse } from '@angular/common/http';
import { computed, effect, inject, Service, signal } from '@angular/core';
import { JobsApi } from '../api/jobs-api';
import { problemMessage } from '../api/problem';
import { collectQuestionNow } from '../collect/collect-question';
import { Formats, I18n } from '../i18n/i18n';
import { Confirmation } from '../shared/confirm/confirmation';
import { StageAct } from '../shell/stage/stage-view';
import { builtInQuestion } from './built-in-question';
import { emptyStages, stageViews } from './stage-views';

/** How often the strip reads the pipeline again while a stage works. */
export const PIPELINE_RUNNING_POLL_MS = 2000;
/** How often it reads it again otherwise, to see the agent's work in the chat. */
export const PIPELINE_IDLE_POLL_MS = 30000;

/**
 * The pipeline for the strip, which every stage screen shows; and starting a collection from its play button.
 * Screens that start a collection themselves call `refresh`; screens that list runs watch `started`.
 */
@Service()
export class PipelineStore {
  private readonly api = inject(JobsApi);
  private readonly confirmation = inject(Confirmation);
  private readonly i18n = inject(I18n);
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

  /** A start request from the strip is on its way. */
  readonly starting = signal(false);
  /** Why the last start from the strip did not happen, kept as the error so its text follows the language. */
  private readonly startFailure = signal<{
    readonly error: unknown;
    readonly what: 'collect' | 'evaluate' | 'stop';
  } | null>(null);
  /** Why the last start from the strip did not happen; `null` after a good one. */
  readonly startError = computed(() => {
    const failure = this.startFailure();
    if (!failure) return null;
    const t = this.i18n.t();
    if (!(failure.error instanceof HttpErrorResponse) || failure.error.status !== 409) {
      return problemMessage(failure.error, t.problem);
    }
    if (failure.what === 'collect') return t.pipeline.alreadyRunning;
    return failure.what === 'evaluate' && isRunRunning(failure.error)
      ? t.pipeline.evaluationRunning
      : problemMessage(failure.error, t.problem);
  });
  /** Grows with every collection started from the UI. */
  readonly started = signal(0);

  constructor() {
    effect((onCleanup) => {
      if (this.resource.isLoading()) return; // the next read is planned after each answer, good or bad
      const timer = setTimeout(
        () => this.resource.reload(),
        this.working() ? PIPELINE_RUNNING_POLL_MS : PIPELINE_IDLE_POLL_MS,
      );
      onCleanup(() => clearTimeout(timer));
    });
  }

  /** The round button of a stage: collect, start the built-in evaluation or stop it. */
  async act(act: StageAct): Promise<void> {
    switch (act) {
      case 'collect':
        return this.start();
      case 'evaluate':
        return this.startEvaluation();
      case 'stop':
        return this.stopEvaluation();
      case 'stopping':
      case 'off':
      case 'settings':
        return;
    }
  }

  /** Starts the built-in evaluation once the user agreed to its limits and to the texts going to the provider. */
  async startEvaluation(): Promise<void> {
    this.starting.set(true);
    this.startFailure.set(null);
    try {
      const settings = await this.api.readModelSettings().catch(() => null);
      const evaluate = this.value()?.evaluate;
      const question = builtInQuestion(this.i18n.t().pipeline.builtIn.question, settings, {
        filter: evaluate?.waitingForFilter ?? 0,
        rating: evaluate?.waitingForRating ?? 0,
      });
      if (!(await this.confirmation.ask(question))) return;
      await this.api.startBuiltIn();
    } catch (error) {
      this.startFailure.set({ error, what: 'evaluate' });
    } finally {
      this.starting.set(false);
      this.reload();
    }
  }

  /** Asks the built-in run to stop; the strip shows it stopping until the call under way ends. */
  async stopEvaluation(
    runId: string | null | undefined = this.value()?.evaluate.builtIn.runId,
  ): Promise<void> {
    if (!runId) return;
    this.starting.set(true);
    this.startFailure.set(null);
    try {
      await this.api.stopBuiltIn(runId);
    } catch (error) {
      this.startFailure.set({ error, what: 'stop' });
    } finally {
      this.starting.set(false);
      this.reload();
    }
  }

  /** Collects every enabled source once the user agreed to the requests it sends. */
  async start(): Promise<void> {
    this.starting.set(true);
    this.startFailure.set(null);
    try {
      const ask = { source: null, dryRun: false };
      if (
        !(await this.confirmation.ask(
          await collectQuestionNow({ t: this.i18n.t(), f: this.i18n.formats() }, this.api, ask),
        ))
      )
        return;
      await this.collect();
    } finally {
      this.starting.set(false);
    }
  }

  private async collect(): Promise<void> {
    try {
      await this.api.startCollection({ source: null, dryRun: false });
    } catch (error) {
      this.startFailure.set({ error, what: 'collect' });
    } finally {
      this.refresh();
    }
  }

  /** Reads the pipeline again after the user changed a vacancy, so the counts of the strip follow. */
  reload(): void {
    this.resource.reload();
  }

  /** Reads the pipeline again after a collection started elsewhere. */
  refresh(): void {
    this.started.update((n) => n + 1);
    this.resource.reload();
  }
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
