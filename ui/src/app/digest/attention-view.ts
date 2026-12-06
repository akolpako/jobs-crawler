import { Attention } from '../api/pipeline';
import type { Catalog } from '../i18n/en';
import { Formats } from '../i18n/i18n';
import { AttentionItem } from './attention/attention';

/** The catalog and formats the cards are written in. */
interface Words {
  readonly t: Catalog;
  readonly f: Formats;
}

/**
 * What `GET /api/pipeline` says needs attention, in words of the catalog by its kind and with the screen where it is
 * handled; a kind the catalog does not know reads as the server names it.
 */
export function attentionItems(
  t: Catalog,
  f: Formats,
  attention: readonly Attention[],
): AttentionItem[] {
  return attention.map((item) => attentionItem({ t, f }, item));
}

function attentionItem({ t, f }: Words, item: Attention): AttentionItem {
  const w = t.digest.kinds;
  const kind: string = item.kind;
  switch (kind) {
    case 'source_blocked':
      return sourceBlocked({ t, f }, item);
    case 'source_empty':
      return toCollect(t, 'warn', w.source_empty(sourceName(t, item)));
    case 'budget_spent':
      return toCollect(t, 'warn', w.budget_spent(sourceName(t, item)));
    case 'run_failed':
      return item.stage === 'collect' ? collectFailed(t, item) : evaluationFailed(t, item);
    case 'evaluation_failed':
      return builtInFailed(t, item);
    case 'closed_in_preparation':
      return {
        status: 'fail',
        text: w.closed_in_preparation(item.company, item.role),
        linkLabel: t.digest.links.vacancy,
        link: `/vacancy/${item.vacancyId ?? ''}`,
      };
    case 'agent_queue':
      return {
        status: 'idle',
        text: w.agent_queue(item.waiting ?? 0),
        linkLabel: t.screens.evaluate,
        link: '/evaluate',
        queryParams: { view: 'waiting' },
      };
    case 'duplicates_waiting':
      return {
        status: 'idle',
        text: w.duplicates_waiting(item.waiting ?? 0),
        linkLabel: t.screens.review,
        link: '/review',
        queryParams: { list: 'duplicates' },
      };
    case 'places_waiting':
      return {
        status: 'idle',
        text: `${placesWaiting(t, item)}.`,
        linkLabel: t.digest.links.places,
        link: '/settings/places',
      };
    case 'cv_missing':
      return {
        status: 'idle',
        text: w.cv_missing,
        linkLabel: t.digest.links.cv,
        link: '/prepare',
        queryParams: { list: 'cv' },
      };
    case 'proposals_waiting':
      return {
        status: 'idle',
        text: w.proposals_waiting(item.waiting ?? 0),
        linkLabel: t.digest.links.proposals,
        link: '/settings/proposals',
      };
    default:
      return { status: 'warn', text: kind, linkLabel: t.screens.digest, link: '/digest' };
  }
}

function toCollect(t: Catalog, status: AttentionItem['status'], text: string): AttentionItem {
  return { status, text, linkLabel: t.screens.collect, link: '/collect/runs' };
}

/** "3 unrecognised places, 1 possible duplicate place": only the parts that wait. */
function placesWaiting(t: Catalog, item: Attention): string {
  const w = t.digest.kinds;
  const unrecognised = item.unrecognisedPlaces ?? 0;
  const duplicates = item.duplicatePlaces ?? 0;
  return [
    ...(unrecognised > 0 ? [w.unrecognisedPlaces(unrecognised)] : []),
    ...(duplicates > 0 ? [w.duplicatePlaces(duplicates)] : []),
  ].join(', ');
}

function sourceName(t: Catalog, item: Attention): string {
  return item.name ?? item.source ?? t.digest.kinds.aSource;
}

function sourceBlocked({ t, f }: Words, item: Attention): AttentionItem {
  const w = t.digest.kinds;
  const at = item.at ? f.time(item.at) : null;
  const inARow = item.blockedInARow !== null && item.blockedInARow > 1 ? item.blockedInARow : null;
  const cooling = item.coolingUntil ? ` ${w.coolingUntil(f.dayTime(item.coolingUntil))}` : '';
  return toCollect(t, 'warn', `${w.source_blocked(sourceName(t, item), at, inARow)}${cooling}`);
}

function collectFailed(t: Catalog, item: Attention): AttentionItem {
  return toCollect(t, 'fail', t.digest.kinds.collectFailed(sourceName(t, item), item.error));
}

function evaluationFailed(t: Catalog, item: Attention): AttentionItem {
  const w = t.digest.kinds;
  const step = item.stage ? (w.steps[item.stage] ?? item.stage) : w.evaluation;
  return {
    status: 'fail',
    text: w.evaluationFailed(step, item.error),
    linkLabel: t.screens.evaluate,
    link: '/evaluate',
    queryParams: { view: 'runs' },
  };
}

/** Reasons the user fixes in Settings → AI; the others only wait, so their line leads to the runs. */
const FIXED_IN_SETTINGS: ReadonlySet<string> = new Set([
  'key_rejected',
  'billing',
  'model_unavailable',
]);

function builtInFailed(t: Catalog, item: Attention): AttentionItem {
  const w = t.digest.kinds;
  const reason = item.reason ?? '';
  const text =
    reason === 'rejected_request'
      ? w.builtInRejected(item.error)
      : (w.builtInFailed[reason] ?? w.builtInFailedOther);
  return FIXED_IN_SETTINGS.has(reason)
    ? { status: 'fail', text, linkLabel: t.digest.links.ai, link: '/settings/ai' }
    : {
        status: 'fail',
        text,
        linkLabel: t.screens.evaluate,
        link: '/evaluate',
        queryParams: { view: 'runs' },
      };
}
