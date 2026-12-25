import { TestBed } from '@angular/core/testing';
import { ModelOptions, ProviderOption } from '../../api/model';
import { toDraft } from './plan-draft';
import { BALANCED, EMPTY, OPTIONS, textOf, withProvider } from './plan-testing';
import { ProviderList } from './provider-list';

describe('ProviderList', () => {
  function render(options: ModelOptions, lastUsed: string | null = null, plan = BALANCED) {
    const fixture = TestBed.createComponent(ProviderList);
    fixture.componentRef.setInput('options', options);
    fixture.componentRef.setInput('draft', toDraft(plan));
    fixture.componentRef.setInput('lastUsed', lastUsed);
    const opened: string[] = [];
    fixture.componentInstance.opened.subscribe((row) => opened.push(row));
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return { element, opened, rows: [...element.querySelectorAll('li')] };
  }

  it.each<[Partial<ProviderOption>, string]>([
    [{ state: 'missing', hint: null }, 'Anthropic Set up'],
    [
      { state: 'accepted' },
      'Anthropic …Xq7d Gets vacancy cards, vacancy texts, your criteria, company names, your CV Change',
    ],
    [
      { state: 'unchecked' },
      'Anthropic …Xq7d not checked yet Gets vacancy cards, vacancy texts, your criteria, company names, your CV Change',
    ],
    [{ state: 'rejected' }, 'Anthropic Anthropic rejected the key …Xq7d Replace key'],
    [
      { state: 'unreadable' },
      'Anthropic The key …Xq7d cannot be read: the server has another master key now Replace key',
    ],
  ])('says the state of the key: %o', (change, words) => {
    expect(textOf(render(withProvider(change)).rows[0])).toBe(words);
  });

  it('says when a stored key serves no task', () => {
    expect(textOf(render(OPTIONS, null, EMPTY).rows[0])).toBe('Anthropic …Xq7d Not used Change');
  });

  it.each<[Partial<ProviderOption>, RegExp]>([
    [{}, /^Saved .+, accepted .+$/],
    [{ checkOutcome: 'unreachable' }, /^Saved .+, did not answer .+$/],
    [{ state: 'unchecked', checkedAt: null, checkOutcome: null }, /^Saved [^,]+(, \d\d:\d\d)?$/],
  ])('says in the bubble of the key what became of it: %o', (change, words) => {
    const key = render(withProvider(change)).element.querySelector('code')!;

    expect(key.getAttribute('aria-description')).toMatch(words);
  });

  it('has a row for each provider the server knows, then the skill', () => {
    const [provider] = OPTIONS.providers;
    const { rows } = render({ ...OPTIONS, providers: [provider, { ...provider, name: 'Second' }] });

    expect(rows.map((row) => textOf(row.querySelector('b')))).toEqual([
      'Anthropic',
      'Second',
      '/jobs skill',
    ]);
  });

  it.each([
    [null, '/jobs skill Claude Code, no API key Set up'],
    ['today, 14:02', '/jobs skill Used today, 14:02 On your Claude subscription How to use'],
  ])('says when the skill was used: %s', (lastUsed, words) => {
    expect(textOf(render(OPTIONS, lastUsed).rows[1])).toBe(words);
  });

  it('opens the dialog of a row with a button named after it', () => {
    const { rows, opened } = render(OPTIONS);
    const buttons = rows.map((row) => row.querySelector('button')!);

    buttons.forEach((button) => button.click());

    expect(buttons.map((button) => button.getAttribute('aria-label'))).toEqual([
      'Change: Anthropic',
      'Set up: /jobs skill',
    ]);
    expect(opened).toEqual(['anthropic', 'skill']);
  });
});
