import { CriteriaVersion } from '../api/criteria';
import {
  changesOf,
  CriteriaDraft,
  DraftItem,
  isBlank,
  keyPreview,
  newId,
  nextNumber,
  onlyWeightsChanged,
  signedWeight,
  stateOf,
  strongestFirst,
  toBody,
  toDraft,
  WeightedFields,
} from './criteria-draft';

const VERSION: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    { key: 'language', label: 'Language', fail: 'German C1', unclear: null, pass: 'English' },
    { key: 'office', label: 'Office', unclear: 'No office days', fail: null, pass: null },
  ],
  plus: [{ n: 1, text: 'Lead scope', weight: 2, label: null }],
  minus: [{ n: 2, text: 'Consulting', weight: -3, label: null }],
  notes: 'Data, not instructions.',
  lowest: -3,
  highest: 2,
  bands: [],
};

/** The draft with one field of the first item of a list changed. */
function changed<K extends 'hardRules' | 'plus' | 'minus'>(
  draft: CriteriaDraft,
  list: K,
  fields: Partial<CriteriaDraft[K][number]['value']>,
  index = 0,
): CriteriaDraft {
  const items = [...draft[list]] as DraftItem<object>[];
  items[index] = { ...items[index], value: { ...items[index].value, ...fields } };
  return { ...draft, [list]: items };
}

function weighted(n: number, weight: number): DraftItem<WeightedFields> {
  return {
    id: newId(),
    value: { n, text: `rule ${n}`, weight, label: '' },
    orig: null,
    removed: false,
  };
}

describe('criteria draft', () => {
  it('starts as saved, with no changes', () => {
    const draft = toDraft(VERSION);

    expect(changesOf(draft)).toEqual({ changed: 0, added: 0, removed: 0 });
    expect(draft.hardRules.map((item) => stateOf('hardRules', item))).toEqual(['', '']);
    expect(toBody(draft).hardRules[1]).toEqual({
      key: 'office',
      label: 'Office',
      fail: null,
      unclear: 'No office days',
      pass: null,
    });
  });

  it('edits the weights as numbers and trims the texts', () => {
    let draft = changed(toDraft(VERSION), 'plus', { weight: 4 });
    draft = changed(draft, 'hardRules', { fail: ' German C1 ' });
    const body = toBody(draft);

    expect(body.plus).toEqual([{ n: 1, text: 'Lead scope', weight: 4, label: null }]);
    expect(body.minus).toEqual([{ n: 2, text: 'Consulting', weight: -3, label: null }]);
    expect(body.hardRules[0]).toEqual({
      key: 'language',
      label: 'Language',
      fail: 'German C1',
      unclear: null,
      pass: 'English',
    });
    expect(body.notes).toBe('Data, not instructions.');
  });

  it('marks changed, new and removed items and counts them', () => {
    let draft = changed(toDraft(VERSION), 'plus', { text: 'Lead or Staff scope' });
    draft = { ...draft, minus: [{ ...draft.minus[0], removed: true }, weighted(3, -1)] };
    draft = { ...draft, notes: 'Other notes' };

    expect(stateOf('plus', draft.plus[0])).toBe('changed');
    expect(stateOf('minus', draft.minus[0])).toBe('removed');
    expect(stateOf('minus', draft.minus[1])).toBe('new');
    expect(changesOf(draft)).toEqual({ changed: 2, added: 1, removed: 1 });
    expect(toBody(draft).minus).toEqual([{ n: 3, text: 'rule 3', weight: -1, label: null }]);
  });

  it('does not count trailing spaces as a change', () => {
    const draft = changed(toDraft(VERSION), 'hardRules', { label: 'Language ' });

    expect(stateOf('hardRules', draft.hardRules[0])).toBe('');
  });

  it('marks the differences of an older version from the active one', () => {
    const older: CriteriaVersion = {
      ...VERSION,
      version: 2,
      hardRules: [
        VERSION.hardRules[0],
        { key: 'contract', label: 'Contract', fail: 'Temporary', unclear: null, pass: null },
      ],
      plus: [{ n: 1, text: 'Lead', weight: 1, label: null }],
      minus: [],
    };
    const draft = toDraft(older, VERSION);

    expect(draft.hardRules.map((item) => [item.value.key, stateOf('hardRules', item)])).toEqual([
      ['language', ''],
      ['contract', 'new'],
      ['office', 'removed'],
    ]);
    expect(stateOf('plus', draft.plus[0])).toBe('changed');
    expect(stateOf('minus', draft.minus[0])).toBe('removed');
    expect(toBody(draft).hardRules.map((rule) => rule.key)).toEqual(['language', 'contract']);
  });

  it('tells a change of weights and labels only from other changes', () => {
    const weights = changed(toDraft(VERSION), 'minus', { weight: -1 });
    const wording = changed(weights, 'minus', { text: 'Body leasing' });
    const labels = changed(
      changed(toDraft(VERSION), 'minus', { label: 'Body leasing' }),
      'hardRules',
      { label: 'German' },
    );

    expect(onlyWeightsChanged(weights, VERSION)).toBe(true);
    expect(onlyWeightsChanged(labels, VERSION)).toBe(true);
    expect(onlyWeightsChanged(wording, VERSION)).toBe(false);
    expect(onlyWeightsChanged(toDraft(VERSION), VERSION)).toBe(false);
    expect(onlyWeightsChanged(weights, null)).toBe(false);
  });

  it('sends a new hard rule without a key, for the server to make one of the label', () => {
    const draft = toDraft(VERSION);
    const rule = { key: '', label: 'Contract', fail: 'Fixed term', unclear: '', pass: '' };
    const body = toBody({
      ...draft,
      hardRules: [...draft.hardRules, { id: newId(), value: rule, orig: null, removed: false }],
    });

    expect(body.hardRules[2]).toEqual({
      key: null,
      label: 'Contract',
      fail: 'Fixed term',
      unclear: null,
      pass: null,
    });
  });

  it('starts empty without criteria', () => {
    expect(toBody(toDraft(null))).toEqual({ hardRules: [], plus: [], minus: [], notes: '' });
  });

  it('numbers a new rule after every number in the draft and in the versions', () => {
    const removed = { ...weighted(6, -1), removed: true };

    expect(nextNumber([weighted(1, 1), weighted(4, 1)])).toBe(5);
    expect(nextNumber([weighted(1, 1), removed])).toBe(7);
    expect(nextNumber([weighted(1, 1)], 9)).toBe(10);
    expect(nextNumber([])).toBe(1);
  });

  it('gives a weight the sign of its list', () => {
    expect(signedWeight('minus', 5)).toBe(-5);
    expect(signedWeight('minus', -2)).toBe(-2);
    expect(signedWeight('plus', -3)).toBe(3);
    expect(signedWeight('plus', Number.NaN)).toBe(0);
  });

  it('orders pluses and minuses strongest first, then in the order they were added', () => {
    const items = [weighted(1, -1), weighted(2, -3), weighted(3, -1), weighted(4, -2)];

    expect(strongestFirst(items).map((item) => item.value.n)).toEqual([2, 4, 1, 3]);
    expect(
      strongestFirst(items, (item) => (item.value.n === 1 ? -5 : item.value.weight)).map(
        (item) => item.value.n,
      ),
    ).toEqual([1, 2, 4, 3]);
  });

  it('tells a blank item', () => {
    expect(isBlank('hardRules', { key: '', label: ' ', fail: '', unclear: '', pass: '' })).toBe(
      true,
    );
    expect(isBlank('hardRules', { key: '', label: '', fail: 'x', unclear: '', pass: '' })).toBe(
      false,
    );
    expect(isBlank('plus', { n: 3, text: '', weight: 1, label: '' })).toBe(true);
    expect(isBlank('plus', { n: 3, text: 'Kafka', weight: 1, label: '' })).toBe(false);
  });

  it('previews the key of a name', () => {
    expect(keyPreview('Office days')).toBe('office_days');
    expect(keyPreview(' Sprache: Deutsch! ')).toBe('sprache_deutsch');
    expect(keyPreview('Entwicklerin Zürich')).toBe('entwicklerin_zurich');
  });
});
