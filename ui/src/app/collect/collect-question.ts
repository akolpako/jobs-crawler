import { JobsApi } from '../api/jobs-api';
import { CollectRequest } from '../api/run';
import { SourceConfig } from '../api/source';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { Question } from '../shared/confirm/question';
import { lengthWords, timeWords } from './cooldown-words';

/** What a start of the collector asks for: one source or every enabled one, live or dry. */
export interface CollectAsk {
  /** `null` for every enabled source. */
  readonly source: string | null;
  readonly dryRun: boolean;
  /** Past the interval and the cooldown after blocks: the user pressed "Start anyway" of a skipped source. */
  readonly force?: boolean;
  /** The name of `source`, for a question asked when the sources cannot be read. */
  readonly name?: string;
}

/** The question before a start and what its yes means. */
export interface CollectQuestion extends Question {
  /** The start goes past the interval and the cooldown of its sources. */
  readonly force: boolean;
}

/** The catalog and formats of the language the question is asked in. */
export interface QuestionWords {
  readonly t: Catalog;
  readonly f: Formats;
}

/**
 * The question before a start: which sources send requests, and at most how many. A source sends at most its pages of
 * every search and, live, `textsPerRun` texts and as many checks of taken-down vacancies; never more than its budget
 * left today. A paused source, after its interval or blocks, is named and sends nothing unless the start is forced: by
 * `ask`, or by a yes when no picked source sends anything otherwise. One without budget sends nothing even then.
 */
export function collectQuestion(
  { t, f }: QuestionWords,
  sources: readonly SourceConfig[] | null,
  ask: CollectAsk,
  now: Date,
): CollectQuestion {
  const w = t.collect.question;
  if (sources === null) return unreadQuestion(t, ask);
  const picked = sources.filter((source) =>
    ask.source === null ? source.enabled && source.adapter : source.id === ask.source,
  );
  const withBudget = picked.filter((source) => budgetLeft(source) > 0);
  const ready = withBudget.filter((source) => !isPaused(source, now));
  const force = ask.force === true || ready.length === 0;
  const asked = force ? withBudget : ready;
  const notes = picked
    .flatMap((source) => [
      ...idleNotes({ t, f }, source, now),
      ...keywordNotes(w, source, !ask.dryRun && asked.includes(source)),
    ])
    .join(' ');
  if (asked.length === 0) {
    return {
      title: w.noneTitle,
      text: notes || w.noneEnabled,
      confirm: null,
      cancel: w.close,
      force: false,
    };
  }
  const who = asked.length === 1 ? nameOf(asked[0]) : w.sources(asked.length);
  const requests = asked.reduce((total, source) => total + requestsAtMost(source, ask.dryRun), 0);
  const most = w.upTo(f.number(requests), requests);
  const go = ask.dryRun ? w.search : w.collect;
  return {
    title: ask.dryRun ? w.searchTitle(who, most) : w.collectTitle(who, most),
    text: notes,
    confirm: force ? w.anyway : go,
    force,
  };
}

/** The question when the sources could not be read: it cannot say how many requests go out. */
function unreadQuestion(t: Catalog, ask: CollectAsk): CollectQuestion {
  const w = t.collect.question;
  const force = ask.force === true;
  return {
    title: ask.name === undefined ? w.readFailedTitle : w.readFailedOneTitle(ask.name),
    text: w.readFailedText,
    confirm: force ? w.anyway : w.collect,
    force,
  };
}

function isPaused(source: SourceConfig, now: Date): boolean {
  return source.nextRunAt !== null && Date.parse(source.nextRunAt) > now.getTime();
}

/** Why the source sends nothing now: its pause, its spent budget or both; empty when it does. */
function idleNotes({ t, f }: QuestionWords, source: SourceConfig, now: Date): string[] {
  const w = t.collect.question;
  const notes: string[] = [];
  if (source.nextRunAt !== null && isPaused(source, now)) {
    notes.push(pauseNote(t, source, timeWords(f, new Date(source.nextRunAt), now)));
  }
  if (budgetLeft(source) <= 0) notes.push(w.noBudget(nameOf(source)));
  return notes;
}

/** Until when the source is paused and, when the server says it, why. */
function pauseNote(t: Catalog, source: SourceConfig, until: string): string {
  const w = t.collect.question;
  const name = nameOf(source);
  if (source.nextRunReason === 'interval') {
    const length = lengthWords(t.collect, source.limits.minIntervalMinutes);
    return w.pausedByInterval(name, until, length);
  }
  if (source.nextRunReason === 'blocked' && source.blockedInARow !== null) {
    return w.pausedByBlocks(name, until, source.blockedInARow);
  }
  return w.paused(name, until);
}

/**
 * A source without keywords searches nothing. A live run it takes part in (`loads`) still sends requests for its
 * waiting texts and the checks of its stored vacancies.
 */
function keywordNotes(
  w: Catalog['collect']['question'],
  source: SourceConfig,
  loads: boolean,
): string[] {
  if (!source.adapter || source.keywords.length > 0) return [];
  return [loads ? w.noKeywordsLoads(nameOf(source)) : w.noKeywords(nameOf(source))];
}

function requestsAtMost(source: SourceConfig, dryRun: boolean): number {
  const { pagesPerQuery, textsPerRun } = source.limits;
  const searches = source.keywords.length * Math.max(1, source.locations.length);
  const pages = searches * pagesPerQuery;
  return Math.min(budgetLeft(source), dryRun ? pages : pages + 2 * textsPerRun);
}

function budgetLeft(source: SourceConfig): number {
  return source.limits.requestsPerDay - source.requestsToday;
}

function nameOf(source: SourceConfig): string {
  return source.badge?.name ?? source.id;
}

/** The question for a start with the sources read fresh: their budget and rest change from one minute to the next. */
export async function collectQuestionNow(
  words: QuestionWords,
  api: JobsApi,
  ask: CollectAsk,
): Promise<CollectQuestion> {
  const sources = await api.readSources().catch(() => null);
  return collectQuestion(words, sources, ask, new Date());
}

/** The request of a start the user agreed to. */
export function collectRequest(ask: CollectAsk, question: CollectQuestion): CollectRequest {
  const { source, dryRun } = ask;
  return question.force ? { source, dryRun, force: true } : { source, dryRun };
}
