import { JobsApi } from '../api/jobs-api';
import { SourceConfig } from '../api/source';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { Question } from '../shared/confirm/question';
import { blockedWords, timeWords } from './cooldown-words';

/** What a start of the collector asks for: one source or every enabled one, live or dry. */
export interface CollectAsk {
  /** `null` for every enabled source. */
  readonly source: string | null;
  readonly dryRun: boolean;
}

/** The catalog and formats of the language the question is asked in. */
export interface QuestionWords {
  readonly t: Catalog;
  readonly f: Formats;
}

/**
 * The question before a start: which sources send requests, and at most how many. A source sends at most its pages of
 * every search and, live, `textsPerRun` texts and as many checks of taken-down vacancies; never more than its budget
 * left today. A source resting after its interval or blocks, or without budget, sends nothing and is named.
 */
export function collectQuestion(
  { t, f }: QuestionWords,
  sources: readonly SourceConfig[] | null,
  ask: CollectAsk,
  now: Date,
): Question {
  const w = t.collect.question;
  if (sources === null) {
    return { title: w.readFailedTitle, text: w.readFailedText, confirm: w.collect };
  }
  const picked = sources.filter((source) =>
    ask.source === null ? source.enabled && source.adapter : source.id === ask.source,
  );
  const idle = picked.map((source) => idleWords({ t, f }, source, now));
  const asked = picked.filter((_, at) => idle[at] === null);
  const requests = asked.reduce((total, source) => total + requestsAtMost(source, ask.dryRun), 0);
  const notes = idle.filter((words) => words !== null).join(' ');
  if (asked.length === 0) {
    return {
      title: w.noneTitle,
      text: notes || w.noneEnabled,
      confirm: w.anyway,
    };
  }
  const who = asked.length === 1 ? nameOf(asked[0]) : w.sources(asked.length);
  const most = w.upTo(f.number(requests), requests);
  return ask.dryRun
    ? { title: w.searchTitle(who, most), text: notes, confirm: w.search }
    : { title: w.collectTitle(who, most), text: notes, confirm: w.collect };
}

/** Why the source sends nothing now; `null` when it does. */
function idleWords({ t, f }: QuestionWords, source: SourceConfig, now: Date): string | null {
  const w = t.collect.question;
  const at = source.nextRunAt;
  if (at !== null && Date.parse(at) > now.getTime()) {
    const blocked = blockedWords(t.collect, source);
    const resting = w.resting(nameOf(source), timeWords(f, new Date(at), now));
    return `${resting}${blocked ? ` (${blocked})` : ''}.`;
  }
  if (budgetLeft(source) <= 0) return w.noBudget(nameOf(source));
  return null;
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
): Promise<Question> {
  const sources = await api.readSources().catch(() => null);
  return collectQuestion(words, sources, ask, new Date());
}
