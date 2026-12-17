import { TestBed } from '@angular/core/testing';
import { de } from '../../i18n/de';
import { en } from '../../i18n/en';
import { ru } from '../../i18n/ru';
import { PIPELINE } from '../../pipeline/test-data';
import { tipOf } from '../../shared/tip/tip-testing';
import { Funnel } from './funnel';

describe('Funnel', () => {
  function render(steps = PIPELINE.funnel): HTMLElement {
    const fixture = TestBed.createComponent(Funnel);
    fixture.componentRef.setInput('steps', steps);
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('names the five steps with their counts for a screen reader', () => {
    expect(render().querySelector('svg')?.getAttribute('aria-label')).toBe(
      'Funnel, all time: Found 452, Fully loaded 166, Rated 15, Shortlisted 1, Applied 0',
    );
  });

  it('shows a branch by its number and word, the whole phrase in its bubble, and leaves zeros out', () => {
    const branches = [...render().querySelectorAll('g[role=img][aria-label]')].filter((g) =>
      g.querySelector('.word'),
    );

    expect(branches.map((g) => g.querySelector('.word')?.textContent?.trim())).toEqual([
      'pending',
      'filtered',
      'merged',
      'filtered',
      'to evaluate',
      'new',
      'watched',
      'rejected',
      'to apply',
    ]);
    expect(tipOf(branches[0])).toBe('128 not loaded yet');
    expect(branches[0].getAttribute('tabindex')).toBe('0');
  });

  it.each([
    [de, '21 seit 30 Tagen in keiner Suche gesehen'],
    [en, '21 not seen in searches for 30 days'],
    [ru, '21 не появлялась в поиске 30 дней'],
  ])("words the unseen closes apart from the employer's", (catalog, phrase) => {
    expect(catalog.digest.chart.phrases['unseen'](21)).toBe(phrase);
    expect(catalog.digest.chart.words['unseen']).toBeTruthy();
  });

  it('draws the unseen branch with its word and phrase', () => {
    const [found, ...rest] = PIPELINE.funnel;
    const steps = [
      { ...found, branches: [{ key: 'unseen' as const, count: 3, waiting: false }] },
      ...rest,
    ];
    const branch = [...render(steps).querySelectorAll('g[role=img][aria-label]')].find(
      (g) => g.querySelector('.word')?.textContent?.trim() === 'not seen',
    );

    expect(tipOf(branch!)).toBe('3 not seen in searches for 30 days');
  });

  it('marks the branches that still wait', () => {
    const element = render();

    expect([...element.querySelectorAll('rect.end.wait')]).toHaveLength(5);
    expect(element.querySelector('.legend')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'waiting out widths not to scale',
    );
  });

  it('says so in one sentence instead of a funnel of zeros when nothing was found', () => {
    const element = render(PIPELINE.funnel.map((step) => ({ ...step, count: 0, branches: [] })));

    expect(element.querySelector('svg')).toBeNull();
    expect(element.textContent?.trim()).toBe('Nothing found yet.');
  });

  it('draws nothing without steps', () => {
    expect(render([]).querySelector('svg')).toBeNull();
  });
});
