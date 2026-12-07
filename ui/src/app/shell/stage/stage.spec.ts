import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Stage } from './stage';
import { StageAct, StageRun, StageView } from './stage-view';

const REST: StageView = {
  key: 'evaluate',
  name: 'Evaluate',
  link: '/evaluate',
  running: false,
  problem: null,
  waitingForUser: 0,
  waitingForAgent: 0,
  facts: [{ count: 0, text: 'waiting for the agent' }],
  drop: '31 filtered out',
  source: null,
  run: null,
  state: null,
};

const COLLECT: StageRun = { act: 'collect', tip: 'Collect now' };

describe('Stage', () => {
  function render(stage: Partial<StageView>, size: 'strip' | 'large' = 'strip', current = false) {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Stage);
    fixture.componentRef.setInput('stage', { ...REST, ...stage });
    fixture.componentRef.setInput('size', size);
    fixture.componentRef.setInput('current', current);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  function marks(element: HTMLElement): string[] {
    return [...element.querySelectorAll('.cnt, .bdg')].map((mark) =>
      mark.className.replace(/\s+/g, ' '),
    );
  }

  describe('in the strip', () => {
    it('is a link with the name and a pale AI mark at rest', () => {
      const { element } = render({});
      const link = element.querySelector('a');

      expect(link?.getAttribute('href')).toBe('/evaluate');
      expect(link?.textContent).toContain('Evaluate');
      expect(link?.title).toBe('0 waiting for the agent');
      expect(marks(element)).toEqual(['cnt ai none']);
      expect(element.classList).not.toContain('running');
    });

    it('counts what waits for the agent and moves while running', () => {
      const { element } = render({ running: true, waitingForAgent: 9 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 9');
      expect(element.classList).toContain('running');
      expect(element.querySelector('svg.pic')?.classList).toContain('running');
    });

    it('shows a problem and what waits for the user in that order', () => {
      const { element } = render({
        problem: 'LinkedIn blocked',
        waitingForUser: 6,
        waitingForAgent: null,
      });

      expect(marks(element)).toEqual(['cnt warn', 'cnt you']);
      expect(element.querySelector('.cnt.warn')?.getAttribute('title')).toBe('LinkedIn blocked');
      expect(element.querySelector('.cnt.you')?.textContent).toContain('6');
      expect(element.querySelector('a')?.title).toBe('LinkedIn blocked; 0 waiting for the agent');
    });

    it('marks the open stage', () => {
      const { element } = render({}, 'strip', true);

      expect(element.querySelector('a')?.getAttribute('aria-current')).toBe('page');
      expect(element.classList).toContain('current');
    });

    it('starts a collection from the play button, grey while running', () => {
      const { element, fixture } = render({
        key: 'collect',
        run: COLLECT,
        waitingForAgent: null,
      });
      let started = 0;
      fixture.componentInstance.act.subscribe(() => started++);
      const play = element.querySelector('button.run') as HTMLButtonElement;

      play.click();
      expect(started).toBe(1);

      fixture.componentRef.setInput('stage', {
        ...REST,
        key: 'collect',
        run: COLLECT,
        running: true,
      });
      fixture.detectChanges();
      expect(play.disabled).toBe(true);
    });

    it('reads a count over 99 as 99+ and keeps the exact one in the tooltip', () => {
      const { element } = render({ waitingForAgent: 333, waitingForUser: 100 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 99+');
      expect(element.querySelector('.cnt.ai')?.getAttribute('title')).toBe(
        '333 wait for the agent',
      );
      expect(element.querySelector('.cnt.you')?.textContent).toContain('99+');
      expect(element.querySelector('.cnt.you')?.getAttribute('title')).toBe('100 wait for you');
    });

    it('says one vacancy waits in the singular', () => {
      const { element } = render({ waitingForAgent: 1, waitingForUser: 1 });

      expect(element.querySelector('.cnt.ai')?.getAttribute('title')).toBe('1 waits for the agent');
      expect(element.querySelector('.cnt.you')?.getAttribute('title')).toBe('1 waits for you');
    });

    it('keeps a count of 99 as it is', () => {
      const { element } = render({ waitingForAgent: 99 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 99');
      expect(element.querySelector('.cnt.ai')?.textContent).not.toContain('99+');
    });

    it('says in its tooltip all that the state line of Digest says in its own', () => {
      const { element } = render({
        state: '2 skipped',
        stateQuery: { view: 'skipped' },
        stateTip: 'The built-in evaluation skips 2 vacancies until a reset',
      });

      expect(element.querySelector('a')?.title).toBe(
        'The built-in evaluation skips 2 vacancies until a reset; 0 waiting for the agent',
      );
    });

    it('has the name in its own element, which a phone hides on the stages that are not open', () => {
      expect(render({}).element.querySelector('.word')?.textContent).toBe('Evaluate');
    });

    it('starts the built-in evaluation from its play button', () => {
      const { element, fixture } = render({
        run: { act: 'evaluate', tip: 'Evaluate with Claude now' },
      });
      const acts: StageAct[] = [];
      fixture.componentInstance.act.subscribe((act) => acts.push(act));
      const play = element.querySelector('button.run') as HTMLButtonElement;

      play.click();

      expect(acts).toEqual(['evaluate']);
      expect(play.getAttribute('aria-label')).toBe('Evaluate with Claude now');
      expect(play.classList).not.toContain('stop');
    });

    it('turns into a violet Stop while the built-in evaluation runs', () => {
      const { element, fixture } = render({
        running: true,
        run: { act: 'stop', tip: 'Stop the evaluation: evaluated 24 · $0.31 of $2.00' },
      });
      const acts: StageAct[] = [];
      fixture.componentInstance.act.subscribe((act) => acts.push(act));
      const stop = element.querySelector('button.run.stop') as HTMLButtonElement;

      stop.click();

      expect(acts).toEqual(['stop']);
      expect(stop.disabled).toBe(false);
      expect(stop.querySelector('rect')).not.toBeNull();
    });

    it('greys Stop out while the run is stopping', () => {
      const { element } = render({
        running: true,
        run: { act: 'stopping', tip: 'stopping… evaluated 24 · $0.31 of $2.00' },
      });

      expect((element.querySelector('button.run.stop') as HTMLButtonElement).disabled).toBe(true);
    });

    it('greys play out when nothing waits', () => {
      const { element } = render({ run: { act: 'off', tip: 'Nothing to evaluate' } });

      expect((element.querySelector('button.run') as HTMLButtonElement).disabled).toBe(true);
    });

    it('links a grey play to Settings → AI without a key', () => {
      const { element } = render({ run: { act: 'settings', tip: 'Set an API key' } });
      const link = element.querySelector('a.run.off');

      expect(link?.getAttribute('href')).toBe('/settings/ai');
      expect(link?.getAttribute('aria-label')).toBe('Set an API key');
      expect(element.querySelector('button.run')).toBeNull();
    });

    it('has no play button on other stages', () => {
      expect(render({}).element.querySelector('button.run')).toBeNull();
    });
  });

  describe('large', () => {
    it('shows the numbers and what dropped out under the tile', () => {
      const { element } = render({ waitingForAgent: 9 }, 'large');

      expect(element.querySelector('.tile')?.getAttribute('href')).toBe('/evaluate');
      expect(element.querySelector('.name')?.textContent).toBe('Evaluate');
      expect(element.querySelector('.stage-facts')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
        '0 waiting for the agent',
      );
      expect(element.querySelector('.drop')?.textContent).toBe('31 filtered out');
      expect(element.querySelector('.bdg.ai.has b')?.textContent).toBe('9');
    });

    it('puts the problem in place of the violet mark', () => {
      const { element } = render({ problem: 'Run failed', waitingForUser: 2 }, 'large');

      expect(marks(element)).toEqual(['bdg warn', 'bdg ai']);
      expect(element.querySelector('.state')?.textContent).toBe('Run failed');
    });

    it('says how the built-in run goes under the tile', () => {
      const { element } = render(
        {
          running: true,
          state: 'evaluated 24 · $0.31 of $2.00',
          run: { act: 'stop', tip: 'Stop' },
        },
        'large',
      );

      expect(element.querySelector('.state')?.textContent).toBe('evaluated 24 · $0.31 of $2.00');
      expect(element.querySelector('button.run.stop')).not.toBeNull();
    });

    it('links the state line to the list it names', () => {
      const { element } = render(
        {
          link: '/evaluate',
          state: '2 skipped',
          stateQuery: { view: 'skipped' },
          stateTip: 'The built-in evaluation skips 2 vacancies',
        },
        'large',
      );

      const line = element.querySelector('a.state.link');
      expect(line?.getAttribute('href')).toBe('/evaluate?view=skipped');
      expect(line?.getAttribute('title')).toBe('The built-in evaluation skips 2 vacancies');
    });

    it('shows the violet mark when the user has something waiting', () => {
      const { element } = render({ waitingForUser: 2, waitingForAgent: null }, 'large');

      expect(marks(element)).toEqual(['bdg you']);
    });
  });
});
