import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { HelpState } from '../help/help-state';
import { StageHint } from './stage-hint';

@Component({
  imports: [StageHint],
  template: `<app-stage-hint title="Schedule" note="on"
    ><p>Every day at 06:00.</p></app-stage-hint
  >`,
})
class Host {}

@Component({
  imports: [StageHint],
  template: `<app-stage-hint collapsible="review" title="Your turn"
    ><p>Decide.</p></app-stage-hint
  >`,
})
class Collapsible {}

describe('StageHint', () => {
  beforeEach(() => localStorage.clear());

  it('says who acts at the stage in a card', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('h2')?.textContent).toBe('Schedule');
    expect(element.querySelector('.note')?.textContent).toBe('on');
    expect(element.querySelector('.hint p')?.textContent).toBe('Every day at 06:00.');
    expect(element.querySelector('button')).toBeNull();
  });

  describe('collapsible', () => {
    function render(): HTMLElement {
      const fixture = TestBed.createComponent(Collapsible);
      fixture.detectChanges();
      return fixture.nativeElement;
    }

    it('is folded to its title in a new browser', () => {
      const element = render();
      const toggle = element.querySelector<HTMLButtonElement>('h2 button');

      expect(toggle?.textContent?.trim()).toBe('Your turn');
      expect(toggle?.getAttribute('aria-expanded')).toBe('false');
      expect(
        element.querySelector(`#${toggle?.getAttribute('aria-controls')}`)?.hasAttribute('hidden'),
      ).toBe(true);
    });

    it('opens and remembers it', () => {
      const element = render();
      const toggle = element.querySelector<HTMLButtonElement>('h2 button');

      toggle?.click();
      TestBed.tick();

      expect(toggle?.getAttribute('aria-expanded')).toBe('true');
      expect(element.querySelector('.body')?.hasAttribute('hidden')).toBe(false);
      expect(localStorage.getItem('jobs.hints.open')).toBe('["review"]');
    });

    it('starts open when the user opened it before', () => {
      TestBed.inject(HelpState).setHintOpen('review', true);

      const element = render();

      expect(element.querySelector('h2 button')?.getAttribute('aria-expanded')).toBe('true');
    });

    it('stays folded when another stage is open', () => {
      TestBed.inject(HelpState).setHintOpen('evaluate', true);

      expect(render().querySelector('h2 button')?.getAttribute('aria-expanded')).toBe('false');
    });
  });
});
