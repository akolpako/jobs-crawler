import { CLOSED_LIST, firstList, nextList, PREPARE_LISTS, prepareList } from './prepare-lists';

const [READY, WORK, TODO] = PREPARE_LISTS;

describe('Prepare lists', () => {
  it('opens the first list with rows', () => {
    expect(firstList({ ready: 0, work: 0, todo: 2, closed: 0 })).toBe(TODO);
    expect(firstList({ ready: 0, work: 1, todo: 2, closed: 0 })).toBe(WORK);
  });

  it('opens Ready to apply when no list of the three has rows, Closed never', () => {
    expect(firstList({ ready: 0, work: 0, todo: 0, closed: 4 })).toBe(READY);
  });

  it('waits until the three lists are counted, not for Closed', () => {
    expect(firstList({ ready: 0, work: null, todo: 2, closed: 0 })).toBeNull();
    expect(firstList({ ready: 0, work: 0, todo: 2, closed: null })).toBe(TODO);
  });

  it('leads an empty list to the first other list with rows, or nowhere', () => {
    expect(nextList(READY, { ready: 0, work: 0, todo: 2, closed: 0 })).toBe(TODO);
    expect(nextList(TODO, { ready: 1, work: 3, todo: 0, closed: 0 })).toBe(READY);
    expect(nextList(WORK, { ready: 0, work: 0, todo: 0, closed: 5 })).toBeNull();
  });

  it('finds Closed by its id from the query', () => {
    expect(prepareList('closed')).toBe(CLOSED_LIST);
    expect(prepareList('archive')).toBeNull();
  });
});
