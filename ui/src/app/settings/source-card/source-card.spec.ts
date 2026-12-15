import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SourceBadge } from '../../api/source';
import { CardMessage, SourceCard } from './source-card';

@Component({
  imports: [SourceCard],
  template: `
    <app-source-card
      id="jobsch"
      name="jobs.ch"
      [badge]="badge()"
      [adapter]="adapter()"
      [enabled]="enabled()"
      [dirty]="dirty()"
      [busy]="busy()"
      [message]="message()"
      (toggled)="toggled.push($event)"
      (save)="saved = saved + 1"
      (discard)="discarded = discarded + 1"
    >
      <p class="lists">Lists</p>
      <p limits class="limits">Limits</p>
      <span foot class="summary">8 searches a run</span>
    </app-source-card>
  `,
})
class Host {
  readonly badge = signal<SourceBadge | null>({ name: 'jobs.ch', letter: 'J', color: '#1f4fd1' });
  readonly adapter = signal(true);
  readonly enabled = signal(true);
  readonly dirty = signal(false);
  readonly busy = signal(false);
  readonly message = signal<CardMessage | null>(null);
  readonly toggled: boolean[] = [];
  saved = 0;
  discarded = 0;
}

describe('SourceCard', () => {
  function render(change: (host: Host) => void = () => undefined) {
    const fixture = TestBed.createComponent(Host);
    change(fixture.componentInstance);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    const toggle = element.querySelector<HTMLInputElement>('input[role="switch"]')!;
    const button = (text: string) =>
      [...element.querySelectorAll<HTMLButtonElement>('button')].find(
        (b) => b.textContent?.trim() === text,
      );
    return { fixture, element, host: fixture.componentInstance, toggle, button };
  }

  it('shows the badge, the name, the lists, the limits and the summary', () => {
    const { element, toggle, button } = render();

    expect(element.querySelector('section')?.getAttribute('aria-label')).toBe('jobs.ch');
    expect(element.querySelector('.badge')?.textContent?.trim()).toBe('J');
    expect(element.querySelector('h3')?.textContent).toBe('jobs.ch');
    expect(element.querySelector('app-pill')).toBeNull();
    expect(element.querySelector('.body .lists')).not.toBeNull();
    expect(element.querySelector('.body + .limits')).not.toBeNull();
    expect(element.querySelector('.foot .summary')).not.toBeNull();
    expect(toggle.closest('label')?.textContent?.trim()).toBe('Collect');
    expect(toggle.checked).toBe(true);
    expect(toggle.disabled).toBe(false);
    expect(button('Save')).toBeUndefined();
  });

  it('says a switched off source by the switch alone', () => {
    const { element, toggle } = render((host) => host.enabled.set(false));

    expect(element.querySelector('app-pill')).toBeNull();
    expect(toggle.checked).toBe(false);
  });

  it('cannot switch on a source without an adapter', () => {
    const { element, toggle } = render((host) => {
      host.adapter.set(false);
      host.badge.set(null);
    });

    expect(element.querySelector('app-pill')).toBeNull();
    expect(element.querySelector('.badge.none')?.textContent).toBe('?');
    expect(toggle.checked).toBe(false);
    expect(toggle.disabled).toBe(true);
  });

  it('emits the flipped switch', () => {
    const { host, toggle } = render();

    toggle.click();

    expect(host.toggled).toEqual([false]);
  });

  it('offers Discard and Save while the draft differs, and waits during a save', () => {
    const { fixture, host, button, toggle } = render((h) => h.dirty.set(true));

    button('Save')!.click();
    button('Discard')!.click();
    expect([host.saved, host.discarded]).toEqual([1, 1]);
    expect(button('Save')!.hasAttribute('data-edit-handoff')).toBe(true);

    host.busy.set(true);
    fixture.detectChanges();
    button('Save')!.click();
    button('Discard')!.click();
    toggle.click();

    const controls = [button('Save')!, button('Discard')!, toggle];
    expect(controls.map((control) => control.getAttribute('aria-disabled'))).toEqual([
      'true',
      'true',
      'true',
    ]);
    expect([host.saved, host.discarded, host.toggled]).toEqual([1, 1, []]);
    expect(toggle.checked).toBe(true);
  });

  it('shows the message of the last save', () => {
    const { element } = render((host) =>
      host.message.set({ kind: 'error', text: 'Someone saved jobs.ch' }),
    );

    const message = element.querySelector('.messages .msg');
    expect(message?.textContent).toBe('Someone saved jobs.ch');
    expect(message?.classList).toContain('notice-error');
  });
});
