import { APPLY_LIST, CLOSED_LIST, prepareList } from './prepare-lists';

describe('Prepare lists', () => {
  it('finds a list by its id from the query', () => {
    expect(prepareList('apply')).toBe(APPLY_LIST);
    expect(prepareList('closed')).toBe(CLOSED_LIST);
  });

  it('knows no list of the old Prepare', () => {
    expect([prepareList('ready'), prepareList('work'), prepareList('todo')]).toEqual([
      null,
      null,
      null,
    ]);
  });
});
