import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { StageView } from '../stage/stage-view';
import { Pipeline } from './pipeline';

function stage(key: StageView['key'], overrides: Partial<StageView> = {}): StageView {
  return {
    key,
    name: key.charAt(0).toUpperCase() + key.slice(1),
    link: '/' + key,
    running: false,
    problem: null,
    waitingForUser: 0,
    waitingForAgent: null,
    facts: [],
    drop: null,
    source: null,
    run: key === 'collect' ? { act: 'collect', tip: 'Collect now' } : null,
    state: null,
    ...overrides,
  };
}

const STAGES = [
  stage('collect', { running: true }),
  stage('evaluate', { waitingForAgent: 9 }),
  stage('review', { waitingForUser: 6 }),
  stage('prepare', { waitingForAgent: null, waitingForUser: 1 }),
  stage('applied'),
];

describe('Pipeline', () => {
  function render(size: 'strip' | 'large', current: string | null = 'review') {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Pipeline);
    fixture.componentRef.setInput('stages', STAGES);
    fixture.componentRef.setInput('size', size);
    fixture.componentRef.setInput('current', current);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it.each(['strip', 'large'] as const)('shows the five stages in order as %s', (size) => {
    const { element } = render(size);

    expect(
      [...element.querySelectorAll('li.stage')].map((li) => li.getAttribute('data-stage')),
    ).toEqual(['collect', 'evaluate', 'review', 'prepare', 'applied']);
    expect(element.querySelectorAll('li.sep')).toHaveLength(4);
    expect(element.querySelector('ol')?.classList).toContain(size);
  });

  it('marks the open stage', () => {
    const { element } = render('strip');

    expect(element.querySelector('[aria-current=page]')?.getAttribute('href')).toBe('/review');
  });

  it('runs a square to the next stage from the working one', () => {
    const { element } = render('strip');
    const seps = [...element.querySelectorAll('li.sep')];

    expect(seps.map((sep) => sep.classList.contains('moving'))).toEqual([
      true,
      false,
      false,
      false,
    ]);
  });

  it('passes the play button of Collect on', () => {
    const { element, fixture } = render('strip', null);
    const started: string[] = [];
    fixture.componentInstance.act.subscribe((act) => started.push(act));
    fixture.componentRef.setInput('stages', [stage('collect'), ...STAGES.slice(1)]);
    fixture.detectChanges();

    (element.querySelector('button.run') as HTMLButtonElement).click();

    expect(started).toEqual(['collect']);
    expect(element.querySelector('[aria-current]')).toBeNull();
  });
});
