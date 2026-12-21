import { usd } from '../api/money';
import { ModelCall, ModelRetry, WrongPlace } from '../api/model-calls';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { KvPair } from '../shared/kv/kv';
import { tokens } from './built-in-run';

type Words = Catalog['evaluate']['runs']['history'];

/** One call that asked the model about a vacancy: what the call got back and what became of this vacancy in it. */
export interface Attempt {
  readonly callId: string;
  /** `Attempt 2, correction`. */
  readonly head: string;
  /** `returned 4 of 4, 2 with errors`, or why no answer came. */
  readonly answer: string;
  /** What this call said about the vacancy; empty when it said nothing. */
  readonly fate: string;
  /** The places of the call whose answer was not taken. */
  readonly places: readonly WrongPlace[];
  /** The answer of the call is still kept and can be read. */
  readonly kept: boolean;
}

/** A call with places whose answer was not taken. */
export interface PlacesCall {
  readonly callId: string;
  readonly head: string;
  readonly places: readonly WrongPlace[];
}

/** The calls of one step that asked about a vacancy, in the order they were made. */
export function vacancyAttempts(
  words: Words,
  calls: readonly ModelCall[],
  vacancyId: string,
  stage: string,
): readonly Attempt[] {
  return calls
    .filter((call) => call.stage === stage && call.asked.includes(vacancyId))
    .map((call) => ({
      callId: call.id,
      head: head(words, call),
      answer: call.failure
        ? words.noAnswer(words.failures[call.failure])
        : words.returned(call.returned, call.asked.length, withErrors(call)),
      fate: call.failure ? '' : fate(words, call, vacancyId),
      places: wrongPlaces(call),
      kept: call.answerUntil !== null,
    }));
}

/**
 * The calls with places not taken that stand under no skipped vacancy, in the order they were made: a correction got
 * their vacancies through, or they asked about places only.
 *
 * @param shown the ids of the calls already listed under a vacancy
 */
export function otherPlacesCalls(
  words: Words,
  calls: readonly ModelCall[],
  shown: ReadonlySet<string>,
): readonly PlacesCall[] {
  return calls
    .filter((call) => !shown.has(call.id) && wrongPlaces(call).length > 0)
    .map((call) => ({ callId: call.id, head: head(words, call), places: wrongPlaces(call) }));
}

/** The retries by step and reason as rows: calls, tokens and cost of each. */
export function retryPairs(
  words: Words,
  f: Formats,
  steps: Catalog['evaluate']['steps'],
  retries: readonly ModelRetry[],
): readonly KvPair[] {
  return retries.map((retry) => ({
    label: `${retry.stage === 'rating' ? steps.rating : steps.filter} · ${words.kinds[retry.reason]}`,
    value: words.retryLine(
      retry.calls,
      tokens(f, retry.tokens.input),
      tokens(f, retry.tokens.output),
      retry.costUsd === null ? null : usd(retry.costUsd),
    ),
  }));
}

function head(words: Words, call: ModelCall): string {
  return call.cause === 'first'
    ? words.attempt(call.attempt)
    : `${words.attempt(call.attempt)}, ${words.causes[call.cause]}`;
}

function wrongPlaces(call: ModelCall): readonly WrongPlace[] {
  return call.places?.wrong ?? [];
}

function withErrors(call: ModelCall): number {
  return new Set(call.errors.map((error) => error.vacancyId)).size;
}

function fate(words: Words, call: ModelCall, vacancyId: string): string {
  const errors = call.errors.filter((error) => error.vacancyId === vacancyId);
  if (errors.length > 0) {
    return words.failed(
      errors.map((error) => `${words.kinds[error.kind]}: ${error.problem}`).join('; '),
    );
  }
  if (call.missing.includes(vacancyId)) return words.missing;
  if (call.accepted.includes(vacancyId)) return words.taken;
  return '';
}
