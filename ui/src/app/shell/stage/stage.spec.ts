import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18n } from '../../i18n/i18n';
import { Language } from '../../i18n/language';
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
  details: ['31 filtered'],
  source: null,
  run: null,
  state: null,
};

const COLLECT: StageRun = { act: 'collect', tip: 'Collect now' };

describe('Stage', () => {
  function render(stage: Partial<StageView>, size: 'strip' | 'large' = 'strip', current = false) {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: '**', children: [] }])],
    });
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
      expect(link?.hasAttribute('title')).toBe(false);
      expect(marks(element)).toEqual(['cnt ai none']);
      expect(element.classList).not.toContain('running');
    });

    it('counts what waits for the agent and moves while running', () => {
      const { element } = render({ running: true, waitingForAgent: 9 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 9');
      expect(element.classList).toContain('running');
      expect(element.querySelector('svg.pic')?.classList).toContain('running');
    });

    it.each<[Language, string]>([
      ['de', 'KI 9'],
      ['ru', 'ИИ 9'],
    ])('names the mark of the agent in the interface language: %s', async (language, text) => {
      const { fixture, element } = render({ running: true, waitingForAgent: 9 });

      await TestBed.inject(I18n).use(language);
      fixture.detectChanges();

      expect(element.querySelector('.cnt.ai')?.textContent).toContain(text);
    });

    it('shows a problem and what waits for the user in that order', () => {
      const { element } = render({
        problem: 'LinkedIn blocked',
        waitingForUser: 6,
        waitingForAgent: null,
      });

      expect(marks(element)).toEqual(['cnt warn', 'cnt you']);
      expect(element.querySelector('.cnt.warn .sr-only')?.textContent).toBe(': LinkedIn blocked');
      expect(element.querySelector('.cnt.you')?.textContent).toContain('6');
    });

    it.each(['mouseenter', 'focusin', 'click'])('opens no bubble on %s', (event) => {
      const { element, fixture } = render({ problem: 'LinkedIn blocked', waitingForAgent: 333 });
      const link = element.querySelector('a') as HTMLAnchorElement;

      link.dispatchEvent(new MouseEvent(event, { bubbles: true, cancelable: true }));
      fixture.detectChanges();

      expect(document.querySelector('.tip-bubble:not([hidden])')).toBeNull();
      expect(link.hasAttribute('aria-description')).toBe(false);
    });

    it('tells a screen reader its name, problem and exact counts', () => {
      const { element } = render({
        problem: 'LinkedIn blocked',
        waitingForAgent: 333,
        waitingForUser: 120,
      });
      const spoken = [...element.querySelectorAll('.word, .sr-only')].map((it) => it.textContent);

      expect(spoken).toEqual([
        'Evaluate',
        ': 333 wait for evaluation',
        ': LinkedIn blocked',
        ' 120 wait for you',
      ]);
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

    it('reads a count over 99 as 99+ and keeps the exact one for a screen reader', () => {
      const { element } = render({ waitingForAgent: 333, waitingForUser: 100 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 99+');
      expect(element.querySelector('.cnt.ai .sr-only')?.textContent).toContain('333');
      expect(element.querySelector('.cnt.you')?.textContent).toContain('99+');
      expect(element.querySelector('.cnt.you .sr-only')?.textContent).toContain('100');
    });

    it('puts no tooltip of the browser on its marks', () => {
      const { element } = render({ waitingForAgent: 1, waitingForUser: 1, problem: 'Run failed' });

      expect(element.querySelectorAll('[title]')).toHaveLength(0);
    });

    it('keeps a count of 99 as it is', () => {
      const { element } = render({ waitingForAgent: 99 });

      expect(element.querySelector('.cnt.ai')?.textContent).toContain('AI 99');
      expect(element.querySelector('.cnt.ai')?.textContent).not.toContain('99+');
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

    it('turns into Stop while a collection runs', () => {
      const { element, fixture } = render({
        key: 'collect',
        running: true,
        run: { act: 'stop-collect', tip: 'Stop' },
      });
      const acts: StageAct[] = [];
      fixture.componentInstance.act.subscribe((act) => acts.push(act));
      const stop = element.querySelector('button.run.stop') as HTMLButtonElement;

      stop.click();

      expect(acts).toEqual(['stop-collect']);
      expect(stop.disabled).toBe(false);
      expect(stop.getAttribute('aria-disabled')).toBeNull();
      expect(stop.querySelector('rect')).not.toBeNull();
    });

    it('greys Stop out while the run is stopping', () => {
      const { element } = render({
        running: true,
        run: { act: 'stopping', tip: 'stopping… evaluated 24 · $0.31 of $2.00' },
      });

      const stop = element.querySelector('button.run.stop') as HTMLButtonElement;
      expect(stop.getAttribute('aria-disabled')).toBe('true');
    });

    it.each(['collect', 'evaluate', 'stop', 'stop-collect'] as const)(
      'keeps the busy %s button focusable and takes no press',
      (act) => {
        const { element, fixture } = render({ run: { act, tip: 'Run' } });
        fixture.componentRef.setInput('busy', true);
        fixture.detectChanges();
        const pressed: StageAct[] = [];
        fixture.componentInstance.act.subscribe((it) => pressed.push(it));
        const button = element.querySelector('button.run') as HTMLButtonElement;

        button.click();

        expect(pressed).toEqual([]);
        expect(button.disabled).toBe(false);
        expect(button.getAttribute('aria-disabled')).toBe('true');
        expect(button.getAttribute('aria-busy')).toBe('true');
      },
    );

    describe.each(['strip', 'large'] as const)('the inactive Stop in the %s', (size) => {
      const ACCENT = 'rgb(1, 2, 3)';
      const INACTIVE = 'rgb(4, 5, 6)';

      function stopOf(stage: Partial<StageView>, busy: boolean): HTMLButtonElement {
        const { element, fixture } = render(stage, size);
        element.style.setProperty('--accent', ACCENT);
        element.style.setProperty('--line-strong', INACTIVE);
        fixture.componentRef.setInput('busy', busy);
        fixture.detectChanges();
        return element.querySelector('button.run.stop') as HTMLButtonElement;
      }

      const background = (button: HTMLButtonElement) => getComputedStyle(button).backgroundColor;

      it('is in the accent colour when it takes a press', () => {
        const stop = stopOf({ running: true, run: { act: 'stop', tip: 'Stop' } }, false);

        expect(background(stop)).toBe(ACCENT);
      });

      it('has the inactive look while its request runs', () => {
        const stop = stopOf({ running: true, run: { act: 'stop', tip: 'Stop' } }, true);

        expect(background(stop)).toBe(INACTIVE);
      });

      it('has the inactive look while the run is stopping', () => {
        const stop = stopOf({ running: true, run: { act: 'stopping', tip: 'Stopping' } }, false);

        expect(background(stop)).toBe(INACTIVE);
      });
    });

    it('greys play out when nothing waits, still pressable for its reason', () => {
      const { fixture, element } = render({ run: { act: 'off', tip: 'Nothing to evaluate' } });
      let started = 0;
      fixture.componentInstance.act.subscribe(() => started++);
      const play = element.querySelector('button.run') as HTMLButtonElement;

      play.click();

      expect(play.getAttribute('aria-disabled')).toBe('true');
      expect(play.disabled).toBe(false);
      expect(started).toBe(0);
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
    it('keeps the details in the bubble of the tile, not under it', () => {
      const { element } = render({ waitingForAgent: 9 }, 'large');

      const tile = element.querySelector('.tile');
      expect(tile?.getAttribute('href')).toBe('/evaluate');
      expect(tile?.getAttribute('aria-description')).toBe('Evaluate: 31 filtered');
      expect(element.querySelector('.name')?.textContent).toBe('Evaluate');
      expect(element.textContent).not.toContain('filtered');
      expect(element.querySelector('.bdg.ai.has b')?.textContent).toBe('9');
    });

    it('puts the problem in place of the violet mark and says it in the bubble', () => {
      const { element } = render({ problem: 'Run failed', waitingForUser: 2 }, 'large');

      expect(marks(element)).toEqual(['bdg warn', 'bdg ai']);
      expect(element.querySelector('.tile')?.getAttribute('aria-description')).toBe(
        'Evaluate: Run failed; 31 filtered',
      );
    });

    it('says how the built-in run goes in the bubble, with nothing under the tile', () => {
      const { element } = render(
        {
          running: true,
          details: [],
          state: 'evaluated 24 · $0.31 of $2.00',
          run: { act: 'stop', tip: 'Stop' },
        },
        'large',
      );

      expect(element.querySelector('.tile')?.getAttribute('aria-description')).toBe(
        'Evaluate: evaluated 24 · $0.31 of $2.00',
      );
      expect(element.querySelector('.state')).toBeNull();
      expect(element.querySelector('button.run.stop')).not.toBeNull();
    });

    it('says in its bubble the whole sentence behind the state line', () => {
      const { element } = render(
        {
          state: '2 skipped',
          stateTip: 'The built-in evaluation skips 2 vacancies until a reset',
        },
        'large',
      );

      expect(element.querySelector('a')?.getAttribute('aria-description')).toBe(
        'Evaluate: The built-in evaluation skips 2 vacancies until a reset; 31 filtered',
      );
    });

    it('shows the violet mark when the user has something waiting', () => {
      const { element } = render({ waitingForUser: 2, waitingForAgent: null }, 'large');

      expect(marks(element)).toEqual(['bdg you']);
    });
  });
});
