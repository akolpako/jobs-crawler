import { Component, inject, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { heldKey, WriteControl, Writes } from './writes';

@Component({
  imports: [WriteControl],
  template: `
    <form (submit)="submitted($event)">
      <input id="field" />
      <button type="submit" id="save" class="btn" [appWrite]="writes.has('a')" (click)="save('a')">
        Save
      </button>
    </form>
    <button type="button" id="other" [appWrite]="writes.has('b')" (click)="save('b')">Other</button>
    @if (replaced()) {
      <button type="button" id="next" appWrite (click)="pressed.push('next')">Next</button>
    }
    <label
      ><input type="checkbox" [appWrite]="writes.has('a')" (change)="pressed.push('switch')" /><span
        >On</span
      ></label
    >
  `,
})
class Host {
  readonly writes = inject(Writes);
  readonly replaced = signal(false);
  readonly pressed: string[] = [];
  readonly answers: { resolve: () => void; reject: (error: Error) => void }[] = [];
  readonly failures: unknown[] = [];
  submits = 0;

  save(key: string): void {
    this.writes
      .run(key, () => {
        this.pressed.push(key);
        return new Promise<void>((resolve, reject) => this.answers.push({ resolve, reject }));
      })
      .catch((error: unknown) => this.failures.push(error));
  }

  submitted(event: Event): void {
    event.preventDefault();
    this.submits++;
  }
}

describe('Writes', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    document.body.append(fixture.nativeElement);
    await fixture.whenStable();
  });

  afterEach(() => fixture.nativeElement.remove());

  function element<T extends HTMLElement = HTMLButtonElement>(selector: string): T {
    return fixture.nativeElement.querySelector(selector) as T;
  }

  function click(selector: string, detail = 1): void {
    element(selector).dispatchEvent(
      new MouseEvent('click', { detail, bubbles: true, cancelable: true }),
    );
  }

  function keydown(selector: string, key: string, repeat: boolean): KeyboardEvent {
    const event = new KeyboardEvent('keydown', { key, repeat, bubbles: true, cancelable: true });
    element(selector).dispatchEvent(event);
    return event;
  }

  async function answered(index = 0): Promise<void> {
    host.answers[index].resolve();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }

  it('sends nothing for a target whose request is in flight', async () => {
    click('#save');
    click('#save');
    await fixture.whenStable();
    click('#save');

    expect(host.pressed).toEqual(['a']);
  });

  it('ignores an activation that reaches run before the control is drawn busy', () => {
    host.save('a');
    host.save('a');

    expect(host.pressed).toEqual(['a']);
  });

  it('locks and unlocks each target by itself', async () => {
    click('#save');
    click('#other');
    await answered(1);

    expect(host.writes.has('a')).toBe(true);
    expect(host.writes.has('b')).toBe(false);
  });

  it('releases the target after the answer', async () => {
    click('#save');
    await answered();
    click('#save');

    expect(host.pressed).toEqual(['a', 'a']);
  });

  it.each([400, 404, 409, 500, 503, 0])(
    'releases the target after a failure with status %i',
    async (status) => {
      click('#save');
      host.answers[0].reject(new Error(String(status)));
      await fixture.whenStable();

      expect(host.writes.has('a')).toBe(false);
      expect(host.failures).toEqual([new Error(String(status))]);
    },
  );

  it('releases the target when the action ends without a request, as after a cancelled question', async () => {
    await host.writes.run('a', async () => false);

    expect(host.writes.has('a')).toBe(false);
  });

  it('keeps the target busy however long the answer takes', async () => {
    vi.useFakeTimers();
    try {
      click('#save');
      await vi.advanceTimersByTimeAsync(3_600_000);

      expect(host.writes.has('a')).toBe(true);
    } finally {
      vi.useRealTimers();
    }
  });

  it('marks a busy control with ARIA, keeps it focusable and never disables it', async () => {
    element('#save').focus();
    click('#save');
    await fixture.whenStable();

    const save = element('#save');
    expect(save.getAttribute('aria-disabled')).toBe('true');
    expect(save.getAttribute('aria-busy')).toBe('true');
    expect(save.hasAttribute('disabled')).toBe(false);
    expect(document.activeElement).toBe(save);

    await answered();

    expect(save.hasAttribute('aria-disabled')).toBe(false);
    expect(save.hasAttribute('aria-busy')).toBe(false);
  });

  it('submits no form from a busy submit button', async () => {
    click('#save');
    await fixture.whenStable();
    click('#save');

    expect(host.submits).toBe(1);
  });

  it('ignores the second click of a double click, though the first is answered already', async () => {
    click('#save');
    await answered();
    click('#save', 2);

    expect(host.pressed).toEqual(['a']);
    expect(host.submits).toBe(1);
  });

  it('ignores the second click of a double click on the button that took the place of the first', async () => {
    host.replaced.set(true);
    await fixture.whenStable();
    click('#next', 2);
    click('#next');

    expect(host.pressed).toEqual(['next']);
  });

  it('takes a click of the keyboard, which counts no clicks', () => {
    click('#save', 0);

    expect(host.pressed).toEqual(['a']);
  });

  it.each(['Enter', ' '])('stops a held "%s" on a control, not the first keydown', (key) => {
    expect(keydown('#save', key, false).defaultPrevented).toBe(false);
    expect(keydown('#save', key, true).defaultPrevented).toBe(true);
  });

  it('leaves a held Tab to the browser', () => {
    expect(keydown('#save', 'Tab', true).defaultPrevented).toBe(false);
  });

  it('keeps a switch as it is for a double click or while busy, on its label too', async () => {
    const box = element<HTMLInputElement>('input[type=checkbox]');
    click('label span');
    click('label span', 2);

    expect(box.checked).toBe(true);

    click('#save');
    await fixture.whenStable();
    click('label span');
    click('input[type=checkbox]');

    expect(box.checked).toBe(true);
    expect(host.pressed).toEqual(['switch', 'a']);
  });
});

describe('heldKey', () => {
  const pressed = (key: string, repeat: boolean) => new KeyboardEvent('keydown', { key, repeat });

  it('takes the first keydown of a shortcut, not the repeated ones', () => {
    expect(heldKey(pressed('s', false))).toBe(false);
    expect(heldKey(pressed('s', true))).toBe(true);
    expect(heldKey(pressed('Enter', true))).toBe(true);
  });

  it.each(['j', 'k', 'ArrowUp', 'ArrowDown', 'Home', 'PageDown'])(
    'lets "%s" repeat by default',
    (key) => {
      expect(heldKey(pressed(key, true))).toBe(false);
    },
  );

  it('lets a screen name the keys that may repeat', () => {
    expect(heldKey(pressed('n', true), ['n'])).toBe(false);
    expect(heldKey(pressed('j', true), ['n'])).toBe(true);
  });
});
