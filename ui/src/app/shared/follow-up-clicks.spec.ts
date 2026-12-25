import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FollowUpClicks } from './follow-up-clicks';
import { Tip } from './tip/tip';

@Component({
  selector: 'app-follow-up-host',
  imports: [Tip],
  template: `
    <button type="button" class="start" (click)="start()">Start</button>
    <span class="chip" appTip="Stack: Java" tipReach>Java</span>
  `,
})
class Host {
  readonly followUps = new FollowUpClicks();
  start(): void {
    this.followUps.started();
  }
}

describe('FollowUpClicks', () => {
  let fixture: ComponentFixture<Host>;
  let now: number;
  const bubble = () => document.querySelector('.tip-bubble');
  const part = (selector: string) => fixture.nativeElement.querySelector(selector) as HTMLElement;

  function fire(
    target: HTMLElement,
    type: string,
    at: number,
    x = 10,
    y = 10,
    detail = 1,
  ): MouseEvent {
    now = at;
    const event = new MouseEvent(type, {
      bubbles: type !== 'mouseenter',
      cancelable: true,
      clientX: x,
      clientY: y,
      detail,
    });
    target.dispatchEvent(event);
    return event;
  }

  function pressOnChip(at: number, x = 10, y = 10): MouseEvent[] {
    const chip = part('.chip');
    return ['pointerdown', 'mouseover', 'mouseenter', 'mousedown', 'mouseup', 'click'].map((type) =>
      fire(chip, type, at, x, y),
    );
  }

  beforeEach(() => {
    now = 1000;
    vi.spyOn(performance, 'now').mockImplementation(() => now);
    fixture = TestBed.createComponent(Host);
    document.body.append(fixture.nativeElement);
    fixture.detectChanges();
    fire(part('.start'), 'click', 1000);
  });

  afterEach(() => {
    fixture.nativeElement.remove();
    document.querySelector('.tip-bubble')?.remove();
    vi.restoreAllMocks();
  });

  it('lets the hover over a chip open the bubble when no write was started', () => {
    fixture.destroy();
    fixture = TestBed.createComponent(Host);
    document.body.append(fixture.nativeElement);
    fixture.detectChanges();

    fire(part('.chip'), 'mouseenter', 1100);

    expect(bubble()?.textContent).toBe('Stack: Java');
  });

  it('opens no bubble under the second tap of a double tap, and gives its press no focus', () => {
    fire(part('.start'), 'click', 1000);
    fixture.detectChanges();

    const [, , , mousedown, , click] = pressOnChip(1030);

    expect(bubble()).toBeNull();
    expect(mousedown.defaultPrevented).toBe(true);
    expect(click.defaultPrevented).toBe(true);
  });

  it('opens the bubble for a press that is far from the click that started the write', () => {
    pressOnChip(1030, 200, 200);

    expect(bubble()?.textContent).toBe('Stack: Java');
  });

  it('swallows the second click of a double click', () => {
    const click = fire(part('.start'), 'click', 1200);

    expect(click.defaultPrevented).toBe(true);
  });

  it('takes a click back at the spot once a click elsewhere came in between', () => {
    fire(part('.chip'), 'click', 1100, 200, 200);

    const click = fire(part('.start'), 'click', 1200);

    expect(click.defaultPrevented).toBe(false);
  });

  it('opens the bubble for a press after the time of a double tap', () => {
    pressOnChip(1600);

    expect(bubble()?.textContent).toBe('Stack: Java');
  });

  describe('a click of the keyboard', () => {
    const KEYBOARD = 0;

    it('is not swallowed after a pointer click that started a write', () => {
      const click = fire(part('.chip'), 'click', 1200, 0, 0, KEYBOARD);

      expect(click.defaultPrevented).toBe(false);
    });

    it('starts no guard: a pointer click that follows it is taken', () => {
      fixture.destroy();
      fixture = TestBed.createComponent(Host);
      document.body.append(fixture.nativeElement);
      fixture.detectChanges();
      fire(part('.start'), 'click', 1000, 0, 0, KEYBOARD);

      const click = fire(part('.chip'), 'click', 1200, 0, 0);

      expect(click.defaultPrevented).toBe(false);
    });

    it('leaves a write of the keyboard with no click to follow', () => {
      fire(part('.chip'), 'click', 1100, 10, 10, KEYBOARD);
      fire(part('.start'), 'click', 1200, 0, 0, KEYBOARD);

      const [, , , , , click] = pressOnChip(1250);

      expect(click.defaultPrevented).toBe(false);
    });
  });

  it('opens the bubble of a hover that no press goes with', () => {
    fire(part('.chip'), 'mouseenter', 1030);

    expect(bubble()?.textContent).toBe('Stack: Java');
  });
});
