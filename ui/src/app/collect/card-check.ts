import { CardCheck, Run } from '../api/run';
import { usd } from '../api/money';
import { AttentionItem } from '../digest/attention/attention';
import { tokens } from '../evaluate/built-in-run';
import { KvPair } from '../shared/kv/kv';
import { LaunchWords, SourceNames } from './launches';

/** The card check of one source of a start in its pane. */
export interface CardCheckFacts {
  readonly id: string;
  readonly pairs: readonly KvPair[];
}

/**
 * What the card check of each source of a start did, its zeros left out; a source without a check, or whose check did
 * nothing, has no block. The source is named when the start has more than one.
 */
export function cardCheckFacts(
  words: LaunchWords,
  runs: readonly Run[],
  names: SourceNames,
): CardCheckFacts[] {
  const source = (run: Run): KvPair[] =>
    runs.length > 1 ? [{ label: words.w.runs.columns.source, value: names(run.source) }] : [];
  return runs.flatMap((run) => {
    if (!run.cardCheck) return [];
    const pairs = facts(words, run.cardCheck);
    return pairs.length > 0 ? [{ id: run.id, pairs: [...source(run), ...pairs] }] : [];
  });
}

function facts({ w, f }: LaunchWords, check: CardCheck): KvPair[] {
  const c = w.runs.cardCheck;
  const counts = [
    [c.checked, check.judged],
    [c.filtered, check.rejected],
    [c.deferred, check.deferred],
    [c.unanswered, check.unanswered],
  ] as const;
  const pairs: KvPair[] = counts
    .filter(([, count]) => count > 0)
    .map(([label, count]) => ({ label, value: f.number(count) }));
  if (check.model !== null) pairs.push({ label: c.model, value: check.model });
  if (check.usage.length === 0) return pairs;
  // The tokens read from or written to the cache were sent too.
  const sent = check.usage.reduce(
    (n, used) => n + used.inputTokens + used.cacheReadTokens + used.cacheWriteTokens,
    0,
  );
  const got = check.usage.reduce((n, used) => n + used.outputTokens, 0);
  pairs.push({ label: c.tokens, value: c.tokensLine(tokens(f, sent), tokens(f, got)) });
  if (check.costUsd !== null) pairs.push({ label: c.cost, value: usd(check.costUsd) });
  return pairs;
}

/** Why the card check of a run stopped before every card was judged; the run itself is not at fault. */
export function cardCheckProblem(
  { w, providers }: LaunchWords,
  run: Run,
  name: string,
): AttentionItem[] {
  const outcome = run.cardCheck?.outcome;
  if (!outcome || outcome === 'done') return [];
  const c = w.runs.cardCheck;
  const settings = { link: '/settings/ai' };
  switch (outcome) {
    case 'limit_cards':
    case 'limit_cost':
    case 'limit_time':
      return [{ status: 'info', label: w.runs.labels.info, text: c.stopped[outcome](name) }];
    case 'no_key':
      return [{ status: 'warn', text: c.stopped.no_key(name), fix: c.fixes.addKey, ...settings }];
    case 'model_unavailable':
    case 'price_unknown':
      return [
        { status: 'warn', text: c.stopped[outcome](name), fix: c.fixes.chooseModels, ...settings },
      ];
    case 'provider_error': {
      const provider = run.cardCheck?.provider;
      const asked = provider ? providers[provider] : null;
      return [{ status: 'warn', text: c.stopped.provider_error(name, asked, serverReason(run)) }];
    }
    case 'malformed_reply':
      return [{ status: 'warn', text: c.stopped.malformed_reply(name) }];
  }
}

/** What the server wrote in the errors of the run about the card check; `null` when it wrote nothing. */
function serverReason(run: Run): string | null {
  const start = `${run.source} card check: `;
  return run.errors.find((error) => error.startsWith(start))?.slice(start.length) ?? null;
}
