import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AiTask, ModelOptions } from '../../api/model';
import { ModelPicker, Picked } from './model-picker';
import { Choice } from './plan-draft';
import { HAIKU, OPTIONS, SONNET, taskOption, textOf, UNPRICED, withProvider } from './plan-testing';
import { chosenModel } from './task-models';

const BALANCED: Choice = { kind: 'preset', tier: 'balanced' };

describe('ModelPicker', () => {
  let fixture: ComponentFixture<ModelPicker>;
  let element: HTMLElement;
  let picked: Picked[];

  async function open(
    task: AiTask,
    options: ModelOptions = OPTIONS,
    choice: Choice = BALANCED,
  ): Promise<void> {
    fixture = TestBed.createComponent(ModelPicker);
    document.body.append(fixture.nativeElement);
    fixture.componentRef.setInput('task', taskOption(task));
    fixture.componentRef.setInput('options', options);
    fixture.componentRef.setInput('chosen', chosenModel(options, task, choice));
    fixture.componentRef.setInput('off', choice.kind === 'off');
    picked = [];
    fixture.componentInstance.picked.subscribe((each) => picked.push(each));
    fixture.detectChanges();
    element = fixture.nativeElement;
    trigger().click();
    await fixture.whenStable();
  }

  const trigger = () => element.querySelector<HTMLButtonElement>('.pick')!;
  const items = () => [...element.querySelectorAll<HTMLButtonElement>('[role=option]')];
  const item = (name: string) => items().find((each) => textOf(each).startsWith(name))!;

  async function press(key: string): Promise<void> {
    document.activeElement!.dispatchEvent(
      new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }),
    );
    await fixture.whenStable();
  }

  /** jsdom knows no popovers: without a style of its own the open list stays hidden and takes no focus. */
  const shown = document.createElement('style');
  shown.textContent = '[popover] { display: block; }';

  beforeEach(() => document.head.append(shown));

  afterEach(() => {
    element.remove();
    shown.remove();
  });

  it('names the task, its model and the provider on the button', async () => {
    await open('rating');

    expect(trigger().getAttribute('aria-label')).toBe('Rating: Sonnet 5.5, Anthropic');
    expect(trigger().getAttribute('aria-expanded')).toBe('true');
  });

  it.each<[Choice, string]>([
    [{ kind: 'unset' }, 'Rating: Choose a model'],
    [{ kind: 'off' }, 'Rating: Off'],
  ])('says there is no model: %o', async (choice, label) => {
    await open('rating', OPTIONS, choice);

    expect(trigger().getAttribute('aria-label')).toBe(label);
  });

  it('lists the models with what they cost the task, the chosen one marked and in focus', async () => {
    await open('rating');

    expect(items().map(textOf)).toEqual([
      'Haiku 5.5 ≈ $0.10',
      'Sonnet 5.5 ≈ $0.50',
      'Opus 5.5 ≈ $1.00',
    ]);
    expect(item('Sonnet').getAttribute('aria-selected')).toBe('true');
    expect(document.activeElement).toBe(item('Sonnet'));
  });

  it('follows its button while an element around it scrolls', async () => {
    await open('rating');
    const scroller = document.createElement('div');
    element.before(scroller);
    scroller.append(element);
    vi.spyOn(trigger(), 'getBoundingClientRect').mockReturnValue(new DOMRect(40, 100, 120, 30));

    scroller.dispatchEvent(new Event('scroll'));

    const menu = element.querySelector<HTMLElement>('[popover]')!;
    expect(menu.style.left).toBe('40px');
    expect(Number.parseFloat(menu.style.top)).toBeGreaterThanOrEqual(130);
    scroller.replaceWith(element);
  });

  it('offers Off only for a task that may be off', async () => {
    await open('translation');

    item('Off').click();

    expect(picked).toEqual([{ kind: 'off' }]);
  });

  it('gives the picked model and the focus back to the button', async () => {
    await open('rating');

    item('Haiku').click();
    await fixture.whenStable();

    expect(picked).toEqual([{ kind: 'model', provider: 'anthropic', model: HAIKU }]);
    expect(items()).toEqual([]);
    expect(document.activeElement).toBe(trigger());
  });

  it('says when a price is unknown', async () => {
    await open('rating', withProvider({ models: [SONNET, UNPRICED] }));

    expect(textOf(item('Sonnet 5.7'))).toBe('Sonnet 5.7 no price');
  });

  it('does not take a model without web search for the briefs', async () => {
    const blind = { ...HAIKU, webSearch: false };
    await open('company_briefs', withProvider({ models: [blind, SONNET] }));

    item('Haiku').click();

    expect(textOf(item('Haiku'))).toBe('Haiku 5.5 no web search');
    expect(item('Haiku').getAttribute('aria-disabled')).toBe('true');
    expect(picked).toEqual([]);
  });

  it.each([
    ['missing', 'Anthropic Set up'],
    ['rejected', 'Anthropic Replace key'],
    ['unreadable', 'Anthropic Replace key'],
  ] as const)('offers a provider to set up while its key is %s', async (state, words) => {
    await open('rating', withProvider({ state }), { kind: 'unset' });

    expect(items().map(textOf)).toEqual([words]);
    items()[0].click();

    expect(picked).toEqual([{ kind: 'setUp', provider: 'anthropic' }]);
  });

  it('groups the models by provider', async () => {
    const [provider] = OPTIONS.providers;
    await open('rating', {
      ...OPTIONS,
      providers: [provider, { ...provider, name: 'Second', state: 'missing' }],
    });

    const groups = [...element.querySelectorAll('[role=group]')];

    expect(groups.map((group) => group.getAttribute('aria-label'))).toEqual([
      'Anthropic',
      'Not set up',
    ]);
  });

  it('moves with the keys and closes on Escape and Tab back to the button', async () => {
    await open('rating');

    await press('ArrowDown');
    expect(document.activeElement).toBe(item('Opus'));
    await press('Home');
    expect(document.activeElement).toBe(item('Haiku'));
    await press('Escape');
    expect(items()).toEqual([]);
    expect(document.activeElement).toBe(trigger());

    trigger().click();
    await fixture.whenStable();
    await press('Tab');
    expect(items()).toEqual([]);
    expect(document.activeElement).toBe(trigger());
  });

  describe('with a long list', () => {
    const MANY = Array.from({ length: 30 }, (_, i) => ({
      ...HAIKU,
      id: `model-${i}`,
      name: `Model ${i}`,
    }));
    const field = () => element.querySelector<HTMLInputElement>('input[type=search]')!;

    async function find(words: string): Promise<void> {
      field().value = words;
      field().dispatchEvent(new Event('input'));
      await fixture.whenStable();
    }

    beforeEach(() => open('rating', withProvider({ models: MANY })));

    it('finds a model by its name from a field in focus', async () => {
      expect(document.activeElement).toBe(field());

      await find('model 17');

      expect(items().map(textOf)).toEqual(['Model 17 ≈ $0.10']);
      await press('ArrowDown');
      expect(document.activeElement).toBe(item('Model 17'));
    });

    it('says when nothing has the name', async () => {
      await find('nothing like it');

      expect(textOf(element.querySelector('.nothing'))).toBe('No such model');
    });
  });

  it('has no field to search in a short list', async () => {
    await open('rating');

    expect(element.querySelector('input')).toBeNull();
  });
});
