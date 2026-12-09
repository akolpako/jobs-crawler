import { TestBed } from '@angular/core/testing';
import { en } from '../i18n/en';
import { AgentConsole, consoleLength } from './agent-console';

const LINES = en.onboarding.evaluate.console;
const ALL = [
  '› /jobs evaluate',
  'evaluation_next_batch · 12 vacancies',
  'evaluation_submit_rating · green 3',
  'Done: 3 in Review',
  '› /jobs prepare',
  'cv_fit_get · Senior Java Engineer',
  'Done: the CV checked against the vacancy',
];

describe('AgentConsole', () => {
  let now = 0;

  beforeEach(() => {
    now = 0;
    vi.useFakeTimers();
    vi.spyOn(performance, 'now').mockImplementation(() => now);
  });
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function render(still: boolean) {
    const fixture = TestBed.createComponent(AgentConsole);
    fixture.componentRef.setInput('lines', LINES);
    fixture.componentRef.setInput('still', still);
    fixture.detectChanges();
    return fixture;
  }

  function at(fixture: ReturnType<typeof render>, ms: number) {
    now = ms;
    vi.advanceTimersByTime(40);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    return [...element.querySelectorAll('p')]
      .filter((p) => !p.classList.contains('wait'))
      .map((p) => p.textContent?.trim());
  }

  function playedTill(ms: number) {
    const fixture = render(false);
    return at(fixture, ms);
  }

  it('shows nothing before the first key', () => {
    expect(playedTill(0)).toEqual([]);
  });

  it('types /jobs evaluate one character after another', () => {
    expect(playedTill(300 + 5 * 40 + 10)).toEqual(['› /jobs']);
  });

  it('shows the output of /jobs evaluate line by line', () => {
    expect(playedTill(300 + 14 * 40 + 350 + 10)).toEqual(ALL.slice(0, 3));
  });

  it('pauses before /jobs prepare', () => {
    expect(playedTill(300 + 14 * 40 + 3 * 350 + 500)).toEqual(ALL.slice(0, 4));
  });

  it('types /jobs prepare and shows its output', () => {
    expect(playedTill(300 + 14 * 40 + 3 * 350 + 600 + 13 * 40 + 10)).toEqual(ALL.slice(0, 6));
  });

  it('stands on all seven lines within 5 s', () => {
    expect(consoleLength(LINES)).toBeLessThanOrEqual(5000);
    expect(playedTill(5000)).toEqual(ALL);
  });

  it('keeps every line in its place while it plays', () => {
    const fixture = render(false);
    at(fixture, 400);
    expect(fixture.nativeElement.querySelectorAll('p').length).toBe(7);
  });

  it('shows all seven lines at once without motion', () => {
    expect(at(render(true), 0)).toEqual(ALL);
  });
});
