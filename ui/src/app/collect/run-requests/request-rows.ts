import { RunNextAttempt, RunRequest } from '../../api/run';
import type { Catalog } from '../../i18n/en';
import { Formats } from '../../i18n/i18n';
import { PillTone } from '../../shared/pill/pill';

type Words = Catalog['collect']['runs']['requests'];
type Seconds = Catalog['collect']['seconds'];

/** What a request asks for: its page stands apart, so a long search is cut before it and not after. */
export interface Asked {
  readonly what: string;
  /** `null` for a posting and for a search whose words were not recorded. */
  readonly page: string | null;
}

/** One attempt of a request in the window: what was asked, how it ended and the facts of the answer. */
export interface RequestRow {
  readonly n: number;
  readonly time: string;
  readonly asked: Asked;
  readonly outcome: string;
  readonly tone: PillTone;
  readonly facts: readonly string[];
}

const TONES: Readonly<Record<RunRequest['outcome'], PillTone>> = {
  ok: 'neutral',
  throttled: 'warn',
  blocked: 'red',
  gone: 'neutral',
  unavailable: 'warn',
  error: 'warn',
};

export function requestRow(
  { runs: { requests: w }, seconds }: Catalog['collect'],
  f: Formats,
  request: RunRequest,
): RequestRow {
  const { retryAfter, found } = request;
  return {
    n: request.n,
    time: f.clock(request.sentAt),
    asked: askedFor(w, request),
    outcome: w.outcomes[request.outcome],
    tone: TONES[request.outcome],
    facts: [
      w.attempt(request.attempt),
      request.status === null ? w.noAnswer : `HTTP ${request.status}`,
      w.ms(request.ms),
      ...(retryAfter ? [`Retry-After ${retryTime(seconds, f, retryAfter)}`] : []),
      ...(found === null ? [] : [w.cards(found)]),
    ],
  };
}

/** `Java, Zurich` and `page 2` for a search, the id for a posting. */
export function askedFor(
  w: Words,
  { endpoint, target, search }: Pick<RunNextAttempt, 'endpoint' | 'target' | 'search'>,
): Asked {
  if (endpoint === 'posting') return { what: w.posting(target), page: null };
  if (search === null) return { what: w.search(target), page: null };
  const what = [search.keywords, search.location].filter(Boolean).join(', ');
  return { what, page: w.page(search.page) };
}

/** `Retry-After` holds seconds or a date of HTTP; anything else reads as the site sent it. */
function retryTime(seconds: Seconds, f: Formats, value: string): string {
  if (/^\d+$/.test(value)) return seconds(Number(value));
  return Number.isNaN(Date.parse(value)) ? value : f.dayTime(new Date(value));
}
