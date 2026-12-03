import { Attention } from '../api/pipeline';
import { AttentionItem } from './attention/attention';

const TIME = new Intl.DateTimeFormat('en-GB', {
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

const UNTIL = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

function plural(n: number, one: string, many: string): string {
  return `${n} ${n === 1 ? one : many}`;
}

/** What `GET /api/pipeline` says needs attention, in words and with the screen where it is handled. */
export function attentionItems(attention: readonly Attention[]): AttentionItem[] {
  return attention.map(attentionItem);
}

function attentionItem(item: Attention): AttentionItem {
  switch (item.kind) {
    case 'source_blocked':
      return sourceBlocked(item);
    case 'source_empty':
      return {
        status: 'warn',
        text: `${sourceName(item)} found nothing where it used to find vacancies; the site may have changed.`,
        linkLabel: 'Collect',
        link: '/collect/runs',
      };
    case 'budget_spent':
      return {
        status: 'warn',
        text: `${sourceName(item)} spent its request budget for today.`,
        linkLabel: 'Collect',
        link: '/collect/runs',
      };
    case 'run_failed':
      return item.stage === 'collect' ? collectFailed(item) : evaluationFailed(item);
    case 'closed_in_preparation':
      return {
        status: 'fail',
        text: `${item.company ?? 'The employer'} took down ${item.role ?? 'a vacancy'} you are preparing.`,
        linkLabel: 'Vacancy',
        link: `/vacancy/${item.vacancyId ?? ''}`,
      };
    case 'agent_queue':
      return {
        status: 'idle',
        text: `${plural(item.waiting ?? 0, 'vacancy waits', 'vacancies wait')} for the agent. Run /jobs evaluate in Claude Code.`,
        linkLabel: 'Evaluate',
        link: '/evaluate',
        queryParams: { view: 'waiting' },
      };
    case 'duplicates_waiting':
      return {
        status: 'idle',
        text: `${plural(item.waiting ?? 0, 'possible duplicate waits', 'possible duplicates wait')} for you to merge or keep apart.`,
        linkLabel: 'Review',
        link: '/review',
        queryParams: { list: 'duplicates' },
      };
    case 'places_waiting':
      return {
        status: 'idle',
        text: `${placesWaiting(item)}.`,
        linkLabel: 'Places',
        link: '/settings/places',
      };
    case 'proposals_waiting':
      return {
        status: 'idle',
        text: `${plural(item.waiting ?? 0, 'proposal', 'proposals')} to change the criteria and the title rules.`,
        linkLabel: 'Proposals',
        link: '/settings/proposals',
      };
    default:
      return { status: 'warn', text: item.kind, linkLabel: 'Digest', link: '/digest' };
  }
}

/** "3 unrecognised places, 1 possible duplicate place": only the parts that wait. */
function placesWaiting(item: Attention): string {
  const unrecognised = item.unrecognisedPlaces ?? 0;
  const duplicates = item.duplicatePlaces ?? 0;
  return [
    ...(unrecognised > 0
      ? [plural(unrecognised, 'unrecognised place', 'unrecognised places')]
      : []),
    ...(duplicates > 0
      ? [plural(duplicates, 'possible duplicate place', 'possible duplicate places')]
      : []),
  ].join(', ');
}

function sourceName(item: Attention): string {
  return item.name ?? item.source ?? 'A source';
}

function sourceBlocked(item: Attention): AttentionItem {
  const at = item.at ? ` at ${TIME.format(new Date(item.at))}` : '';
  const inARow =
    item.blockedInARow !== null && item.blockedInARow > 1
      ? `, ${item.blockedInARow} times in a row`
      : '';
  const cooling = item.coolingUntil
    ? ` Cooling down until ${UNTIL.format(new Date(item.coolingUntil))}.`
    : '';
  return {
    status: 'warn',
    text: `${sourceName(item)} refused the requests${at}${inARow}.${cooling}`,
    linkLabel: 'Collect',
    link: '/collect/runs',
  };
}

/** `: <error>` after the sentence, or the full stop when the run gave none. */
function errorTail(item: Attention): string {
  return item.error ? `: ${item.error}` : '.';
}

function collectFailed(item: Attention): AttentionItem {
  return {
    status: 'fail',
    text: `The run of ${sourceName(item)} failed${errorTail(item)}`,
    linkLabel: 'Collect',
    link: '/collect/runs',
  };
}

function evaluationFailed(item: Attention): AttentionItem {
  return {
    status: 'fail',
    text: `The ${item.stage ?? 'evaluation'} step failed${errorTail(item)}`,
    linkLabel: 'Evaluate',
    link: '/evaluate',
    queryParams: { view: 'runs' },
  };
}
