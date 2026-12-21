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
  rebaseCriteria,
  signedWeight,
  stateOf,
  strongestFirst,
  toBody,
  toDraft,
  WeightedFields,
  withCountryToggled,
} from './criteria-draft';

const VERSION: CriteriaVersion = {
  version: 3,
  createdAt: '2026-11-15T10:00:00Z',
  hardRules: [
    {
      key: 'language',
      label: 'Language',
      fail: 'German C1',
      unclear: null,
      pass: 'English',
      countries: [],
    },
    {
      key: 'office',
      label: 'Office',
      unclear: 'No office days',
      fail: null,
      pass: null,
      countries: [],
    },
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
      countries: [],
    });
  });

  it('keeps the countries of a hard rule while it rejects', () => {
    const country = {
      key: 'country',
      label: 'Country',
      fail: 'Office abroad',
      unclear: null,
      pass: null,
      countries: ['CH'],
    };
    const draft = toDraft({ ...VERSION, hardRules: [country] });

    expect(toBody(draft).hardRules[0].countries).toEqual(['CH']);
    expect(toBody(changed(draft, 'hardRules', { fail: ' ' })).hardRules[0].countries).toEqual([]);
  });

  it('allows a country and releases it, in the saved order when the countries are as saved', () => {
    const [rule] = toDraft({
      ...VERSION,
      hardRules: [{ ...VERSION.hardRules[0], countries: ['ES', 'CH'] }],
    }).hardRules;

    const released = withCountryToggled(rule, 'ES');
    expect(released.value.countries).toEqual(['CH']);
    expect(stateOf('hardRules', released)).toBe('changed');
    const again = withCountryToggled(released, 'ES');
    expect(again.value.countries).toEqual(['ES', 'CH']);
    expect(stateOf('hardRules', again)).toBe('');
  });

  it('does not tell a change of countries from a change of weights only', () => {
    const [rule, ...rest] = toDraft(VERSION).hardRules;
    const draft = changed(
      { ...toDraft(VERSION), hardRules: [withCountryToggled(rule, 'CH'), ...rest] },
      'plus',
      { weight: 5 },
    );

    expect(onlyWeightsChanged(draft, VERSION)).toBe(false);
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
      countries: [],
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
        {
          key: 'contract',
          label: 'Contract',
          fail: 'Temporary',
          unclear: null,
          pass: null,
          countries: [],
        },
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
    const rule = {
      key: '',
      label: 'Contract',
      fail: 'Fixed term',
      unclear: '',
      pass: '',
      countries: [],
    };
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
      countries: [],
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
    expect(
      isBlank('hardRules', { key: '', label: ' ', fail: '', unclear: '', pass: '', countries: [] }),
    ).toBe(true);
    expect(
      isBlank('hardRules', { key: '', label: '', fail: 'x', unclear: '', pass: '', countries: [] }),
    ).toBe(false);
    expect(isBlank('plus', { n: 3, text: '', weight: 1, label: '' })).toBe(true);
    expect(isBlank('plus', { n: 3, text: 'Kafka', weight: 1, label: '' })).toBe(false);
  });

  it('previews the key of a name', () => {
    expect(keyPreview('Office days')).toBe('office_days');
    expect(keyPreview(' Sprache: Deutsch! ')).toBe('sprache_deutsch');
    expect(keyPreview('Entwicklerin Zürich')).toBe('entwicklerin_zurich');
  });
});

describe('rebaseCriteria', () => {
  const BEFORE = { plus: 1, minus: 2 };
  const THEIRS: CriteriaVersion = {
    ...VERSION,
    version: 4,
    hardRules: [{ ...VERSION.hardRules[0], fail: 'German C2' }, VERSION.hardRules[1]],
    plus: [VERSION.plus[0], { n: 2, text: 'Their plus', weight: 1, label: null }],
    notes: 'Their notes.',
  };
  const USED = { plus: 2, minus: 2 };

  const rebased = (draft: CriteriaDraft, now = THEIRS, used = USED) =>
    toBody(rebaseCriteria(draft, now, BEFORE, used));

  it('is the stored criteria when the user changed nothing', () => {
    const draft = rebaseCriteria(toDraft(VERSION), THEIRS, BEFORE, USED);

    expect(toBody(draft)).toEqual(toBody(toDraft(THEIRS)));
    expect(changesOf(draft)).toEqual({ changed: 0, added: 0, removed: 0 });
  });

  it('keeps the changed field and takes the stored one for the others', () => {
    const draft = changed(toDraft(VERSION), 'hardRules', { pass: 'B2' });

    expect(rebased(draft).hardRules[0]).toEqual(
      expect.objectContaining({ fail: 'German C2', pass: 'B2' }),
    );
  });

  it('takes the stored countries of a rule whose countries the user left alone', () => {
    const older = {
      ...VERSION,
      hardRules: [{ ...VERSION.hardRules[0], countries: ['CH'] }],
    };
    const draft = toDraft(older, structuredClone(older));
    const now = { ...older, hardRules: [{ ...older.hardRules[0], countries: ['CH', 'ES'] }] };

    expect(rebaseCriteria(draft, now, USED, USED).hardRules[0].value.countries).toEqual([
      'CH',
      'ES',
    ]);
  });

  it('keeps the changed notes and a removal', () => {
    const [consulting] = toDraft(VERSION).minus;
    const draft = {
      ...toDraft(VERSION),
      notes: 'My notes.',
      minus: [{ ...consulting, removed: true }],
    };

    expect([rebased(draft).notes, rebased(draft).minus]).toEqual(['My notes.', []]);
  });

  it('gives a new plus the next free number when another save took its own', () => {
    const draft = toDraft(VERSION);
    const added = { ...draft, plus: [...draft.plus, weighted(2, 3)] };

    expect(rebased(added).plus.map((plus) => [plus.n, plus.text])).toEqual([
      [1, 'Lead scope'],
      [2, 'Their plus'],
      [3, 'rule 2'],
    ]);
  });

  it('does not give a new plus a number another save used and removed', () => {
    const draft = toDraft(VERSION);
    const added = { ...draft, plus: [...draft.plus, weighted(2, 3)] };

    expect(rebased(added, VERSION).plus.map((plus) => plus.n)).toEqual([1, 3]);
  });

  it('brings back a changed item that is gone as a new one, so its text stays', () => {
    const draft = changed(toDraft(VERSION), 'minus', { text: 'Consulting abroad' });

    const result = rebaseCriteria(draft, { ...THEIRS, minus: [] }, BEFORE, USED);

    expect(result.minus.map((item) => [item.value.text, stateOf('minus', item)])).toEqual([
      ['Consulting abroad', 'new'],
    ]);
  });
});
