import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Stage } from './stage';
import { StageView } from './stage-view';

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
  startable: false,
};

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
        startable: true,
        waitingForAgent: null,
      });
      let started = 0;
      fixture.componentInstance.start.subscribe(() => started++);
      const play = element.querySelector('button.run') as HTMLButtonElement;

      play.click();
      expect(started).toBe(1);

      fixture.componentRef.setInput('stage', {
        ...REST,
        key: 'collect',
        startable: true,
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

    it('keeps a count of 99 as it is', () => {
      const { element } = render({ waitingForAgent: 99 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 99');
      expect(element.querySelector('.cnt.ai')?.textContent).not.toContain('99+');
    });

    it('has the name in its own element, which a phone hides on the stages that are not open', () => {
      expect(render({}).element.querySelector('.word')?.textContent).toBe('Evaluate');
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

    it('shows the violet mark when the user has something waiting', () => {
      const { element } = render({ waitingForUser: 2, waitingForAgent: null }, 'large');

      expect(marks(element)).toEqual(['bdg you']);
    });
  });
});
