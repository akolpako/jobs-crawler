import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AiTask } from '../../api/model';
import { Choice } from './plan-draft';
import { OPTIONS, OPUS, SONNET, taskOption, textOf, UNPRICED, withProvider } from './plan-testing';
import { TaskRow } from './task-row';

const BALANCED: Choice = { kind: 'preset', tier: 'balanced' };
const fixed = (model: string, effort: 'high' | 'max' = 'high'): Choice => ({
  kind: 'fixed',
  provider: 'anthropic',
  model,
  effort,
});

describe('TaskRow', () => {
  let fixture: ComponentFixture<TaskRow>;
  let element: HTMLElement;
  let picked: Choice[];

  function render(task: AiTask, inputs: Record<string, unknown> = {}): void {
    fixture = TestBed.createComponent(TaskRow);
    const all = {
      task: taskOption(task),
      options: OPTIONS,
      choice: BALANCED,
      stored: BALANCED,
      ...inputs,
    };
    Object.entries(all).forEach(([name, value]) => fixture.componentRef.setInput(name, value));
    picked = [];
    fixture.componentInstance.picked.subscribe((each) => picked.push(each));
    fixture.detectChanges();
    element = fixture.nativeElement;
  }

  const button = () => element.querySelector<HTMLButtonElement>('.pick')!;
  const effort = () => element.querySelector<HTMLSelectElement>('select')!;
  const tip = () => element.querySelector('.nm span')!.getAttribute('aria-description');

  async function pick(name: string): Promise<void> {
    button().click();
    await fixture.whenStable();
    [...element.querySelectorAll<HTMLButtonElement>('[role=option]')]
      .find((option) => textOf(option).startsWith(name))!
      .click();
  }

  it('shows the model, its cost and its effort', () => {
    render('rating');

    expect(textOf(button())).toBe('Sonnet 5.5');
    expect(textOf(element.querySelector('.est'))).toBe('≈ $0.50');
    expect(effort().value).toBe('medium');
    expect(effort().getAttribute('aria-label')).toBe('Effort: Rating');
  });

  it('gives a model picked by hand, the same one again nothing', async () => {
    render('rating');

    await pick('Sonnet');
    await pick('Opus');

    expect(picked).toEqual([
      { kind: 'fixed', provider: 'anthropic', model: OPUS.id, effort: 'medium' },
    ]);
  });

  it('keeps the model of the preset when only its effort is changed', () => {
    render('rating');

    effort().value = 'high';
    effort().dispatchEvent(new Event('change'));

    expect(picked).toEqual([fixed(SONNET.id)]);
  });

  it('marks what differs from the stored choice', () => {
    render('rating', { choice: fixed(SONNET.id) });

    expect(button().classList).toContain('changed');
    expect(effort().classList).toContain('changed');
  });

  it('keeps a stored effort the model does not offer in its list', () => {
    render('rating', { choice: fixed(SONNET.id, 'max') });

    expect([...effort().options].map((option) => option.value)).toEqual([
      'max',
      'low',
      'medium',
      'high',
    ]);
    expect(effort().value).toBe('max');
  });

  it('has no effort for a task that is off', () => {
    render('translation', { choice: { kind: 'off' } });

    expect(textOf(button())).toBe('Off');
    expect(effort()).toBeNull();
    expect(textOf(element.querySelector('.est'))).toBe('');
  });

  it('says that the provider no longer offers the model', () => {
    render('rating', { choice: fixed('claude-old') });

    expect(textOf(element.querySelector('.bad'))).toBe('not offered by Anthropic');
    expect(textOf(button())).toBe('claude-old');
  });

  it('says that the price of the model is unknown', () => {
    render('rating', {
      options: withProvider({ models: [UNPRICED] }),
      choice: fixed(UNPRICED.id),
    });

    expect(textOf(element.querySelector('.est'))).toBe('no price');
  });

  it('names in its bubble the model a preset stands in for', () => {
    const tasks = [{ task: 'rating', model: SONNET.id, insteadOf: 'claude-sonnet-6' }];
    render('rating', { options: { ...OPTIONS, presets: [{ tier: 'balanced', tasks }] } });

    expect(tip()).toMatch(/Stands in for claude-sonnet-6, which this key does not offer\.$/);
  });

  it('names in its bubble where the card check stops', () => {
    render('card_check');

    expect(tip()).toMatch(/Stops at \$0\.05 a source\.$/);
  });

  it('links the card check to its sources while it is on', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    render('card_check', { sources: 'Sources: 2 of 3' });
    expect(textOf(element.querySelector('a'))).toBe('Sources: 2 of 3');

    render('card_check', { sources: 'Sources: 2 of 3', choice: { kind: 'off' } });
    expect(element.querySelector('a')).toBeNull();
  });

  it('shows no model in a stage left to the skill', () => {
    render('rating', { agent: true });

    expect(textOf(element)).toBe('Rating');
  });

  it('says that the skill has no second opinion on a rejection', () => {
    render('rejection_check', { agent: true });

    expect(textOf(element)).toBe('Rejection check not used with /jobs');
  });

  it('ties a refusal of the server to the button of the model', () => {
    render('rating', { refusal: 'Rating has no model.' });

    const text = element.querySelector('.notice-error')!;

    expect(textOf(text)).toBe('Rating has no model.');
    expect(button().getAttribute('aria-describedby')).toBe(text.id);
  });
});
