import { JobsApi } from '../api/jobs-api';
import { SourceConfig } from '../api/source';
import { Question } from '../shared/confirm/question';
import { blockedWords, timeWords } from './cooldown-words';

/** What a start of the collector asks for: one source or every enabled one, live or dry. */
export interface CollectAsk {
  /** `null` for every enabled source. */
  readonly source: string | null;
  readonly dryRun: boolean;
}

const READ_FAILED: Question = {
  title: 'Collect from every enabled source?',
  text: 'The sources could not be read, so how many requests it sends is not known.',
  confirm: 'Collect',
};

/**
 * The question before a start: which sources send requests, and at most how many. A source sends at most its pages of
 * every search and, live, `textsPerRun` texts and as many checks of taken-down vacancies; never more than its budget
 * left today. A source resting after its interval or blocks, or without budget, sends nothing and is named.
 */
export function collectQuestion(
  sources: readonly SourceConfig[] | null,
  ask: CollectAsk,
  now: Date,
): Question {
  if (sources === null) return READ_FAILED;
  const picked = sources.filter((source) =>
    ask.source === null ? source.enabled && source.adapter : source.id === ask.source,
  );
  const idle = picked.map((source) => idleWords(source, now));
  const asked = picked.filter((_, at) => idle[at] === null);
  const requests = asked.reduce((total, source) => total + requestsAtMost(source, ask.dryRun), 0);
  const notes = idle.filter((words) => words !== null).join(' ');
  if (asked.length === 0) {
    return {
      title: 'No source sends requests now',
      text: notes || 'No source is enabled.',
      confirm: 'Start anyway',
    };
  }
  const who = asked.length === 1 ? nameOf(asked[0]) : `${asked.length} sources`;
  const most = `up to ${requests} ${requests === 1 ? 'request' : 'requests'}`;
  return ask.dryRun
    ? { title: `Search ${who} without saving, ${most}?`, text: notes, confirm: 'Search' }
    : { title: `Collect from ${who}, ${most}?`, text: notes, confirm: 'Collect' };
}

/** Why the source sends nothing now; `null` when it does. */
function idleWords(source: SourceConfig, now: Date): string | null {
  const at = source.nextRunAt;
  if (at !== null && Date.parse(at) > now.getTime()) {
    const blocked = blockedWords(source);
    return `${nameOf(source)} is resting until ${timeWords(new Date(at), now)}${blocked ? ` (${blocked})` : ''}.`;
  }
  if (budgetLeft(source) <= 0) return `${nameOf(source)} has no requests left today.`;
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
export async function collectQuestionNow(api: JobsApi, ask: CollectAsk): Promise<Question> {
  const sources = await api.readSources().catch(() => null);
  return collectQuestion(sources, ask, new Date());
}
