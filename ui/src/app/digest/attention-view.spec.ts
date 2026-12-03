import { attention } from '../pipeline/test-data';
import { attentionItems } from './attention-view';

describe('attentionItems', () => {
  it('says what happened and where it is handled', () => {
    const items = attentionItems([
      attention({ kind: 'budget_spent', source: 'jobsch', name: 'jobs.ch' }),
      attention({ kind: 'source_empty', source: 'linkedin', name: 'LinkedIn' }),
      attention({
        kind: 'run_failed',
        stage: 'collect',
        source: 'linkedin',
        error: 'answered 999',
      }),
      attention({ kind: 'run_failed', stage: 'rating', error: 'lease expired' }),
      attention({
        kind: 'closed_in_preparation',
        vacancyId: 'v1',
        company: 'Halden Pay',
        role: 'Tech Lead',
      }),
      attention({ kind: 'agent_queue', waiting: 9 }),
    ]);

    expect(items.map((item) => [item.status, item.text, item.link, item.queryParams])).toEqual([
      ['warn', 'jobs.ch spent its request budget for today.', '/collect/runs', undefined],
      [
        'warn',
        'LinkedIn found nothing where it used to find vacancies; the site may have changed.',
        '/collect/runs',
        undefined,
      ],
      ['fail', 'The run of linkedin failed: answered 999', '/collect/runs', undefined],
      ['fail', 'The rating step failed: lease expired', '/evaluate', { view: 'runs' }],
      ['fail', 'Halden Pay took down Tech Lead you are preparing.', '/vacancy/v1', undefined],
      [
        'idle',
        '9 vacancies wait for the agent. Run /jobs evaluate in Claude Code.',
        '/evaluate',
        { view: 'waiting' },
      ],
    ]);
  });

  it('names a blocked source with the time it refused', () => {
    const [item] = attentionItems([
      attention({
        kind: 'source_blocked',
        name: 'LinkedIn',
        at: new Date(2026, 10, 16, 6, 5).toISOString(),
      }),
    ]);

    expect(item.text).toBe('LinkedIn refused the requests at 06:05.');
  });

  it('says how many blocks in a row and until when the source cools down', () => {
    const [item] = attentionItems([
      attention({
        kind: 'source_blocked',
        name: 'LinkedIn',
        at: new Date(2026, 10, 21, 21, 5).toISOString(),
        blockedInARow: 2,
        coolingUntil: new Date(2026, 10, 22, 9, 10).toISOString(),
      }),
    ]);

    expect(item.text).toBe(
      'LinkedIn refused the requests at 21:05, 2 times in a row. Cooling down until 22 Nov, 09:10.',
    );
  });

  it('says how many places wait and sends to Settings → Places', () => {
    const [item] = attentionItems([
      attention({ kind: 'places_waiting', unrecognisedPlaces: 3, duplicatePlaces: 1 }),
    ]);

    expect(item).toEqual({
      status: 'idle',
      text: '3 unrecognised places, 1 possible duplicate place.',
      linkLabel: 'Places',
      link: '/settings/places',
    });
  });

  it.each([
    [1, 0, '1 unrecognised place.'],
    [0, 2, '2 possible duplicate places.'],
  ])('names only the places that wait: %i and %i', (unrecognisedPlaces, duplicatePlaces, text) => {
    const [item] = attentionItems([
      attention({ kind: 'places_waiting', unrecognisedPlaces, duplicatePlaces }),
    ]);

    expect(item.text).toBe(text);
  });

  it('sends possible duplicates to their list in Review', () => {
    const [item] = attentionItems([attention({ kind: 'duplicates_waiting', waiting: 2 })]);

    expect(item).toEqual({
      status: 'idle',
      text: '2 possible duplicates wait for you to merge or keep apart.',
      linkLabel: 'Review',
      link: '/review',
      queryParams: { list: 'duplicates' },
    });
  });

  it('sends the proposals that wait to Settings', () => {
    const [item] = attentionItems([attention({ kind: 'proposals_waiting', waiting: 2 })]);

    expect(item).toEqual({
      status: 'idle',
      text: '2 proposals to change the criteria and the title rules.',
      linkLabel: 'Proposals',
      link: '/settings/proposals',
    });
  });
});
