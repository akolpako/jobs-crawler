import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SourceBadge } from '../../api/source';
import { CardCheckModel, CardMessage, SourceCard } from './source-card';

const READY: CardCheckModel = { problem: null };

@Component({
  imports: [SourceCard],
  template: `
    <app-source-card
      id="jobsch"
      name="jobs.ch"
      [badge]="badge()"
      [terms]="terms()"
      [adapter]="adapter()"
      [enabled]="enabled()"
      [cardCheck]="cardCheck()"
      [cardCheckModel]="cardCheckModel()"
      [dirty]="dirty()"
      [busy]="busy()"
      [message]="message()"
      (toggled)="toggled.push($event)"
      (cardCheckToggled)="checkToggled.push($event)"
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
  readonly terms = signal<string | null>(null);
  readonly adapter = signal(true);
  readonly enabled = signal(true);
  readonly cardCheck = signal(false);
  readonly cardCheckModel = signal<CardCheckModel | null>(null);
  readonly dirty = signal(false);
  readonly busy = signal(false);
  readonly message = signal<CardMessage | null>(null);
  readonly toggled: boolean[] = [];
  readonly checkToggled: boolean[] = [];
  saved = 0;
  discarded = 0;
}

describe('SourceCard', () => {
  function render(change: (host: Host) => void = () => undefined) {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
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

  it.each([true, false])('links the terms of the site, switched on: %s', (enabled) => {
    const { element } = render((host) => {
      host.terms.set('https://www.example.com/terms');
      host.enabled.set(enabled);
    });

    const link = element.querySelector<HTMLAnchorElement>('.head a')!;
    expect(link.textContent?.trim()).toBe('Terms');
    expect(link.getAttribute('aria-label')).toBe('Terms of jobs.ch');
    expect(link.getAttribute('href')).toBe('https://www.example.com/terms');
    expect(link.target).toBe('_blank');
    expect(link.rel).toBe('noopener');
  });

  it('has no link for a source that declares no terms', () => {
    const { element } = render();

    expect(element.querySelector('.head a')).toBeNull();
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

  describe('card check', () => {
    const check = (element: HTMLElement) =>
      element.querySelector<HTMLInputElement>('.check input[role="switch"]');

    it('is left out while the model is unknown, and without an adapter', () => {
      expect(check(render().element)).toBeNull();
      TestBed.resetTestingModule();

      const { element } = render((host) => {
        host.adapter.set(false);
        host.cardCheckModel.set(READY);
      });

      expect(check(element)).toBeNull();
    });

    it('shows the draft, says what goes to the provider and emits the flipped switch', () => {
      const { element, host } = render((h) => {
        h.cardCheckModel.set(READY);
        h.cardCheck.set(true);
      });
      const input = check(element)!;

      expect(input.closest('label')?.textContent?.trim()).toBe(
        'Check cards with the model before downloading',
      );
      expect(input.checked).toBe(true);
      expect(input.disabled).toBe(false);
      const about = element.querySelector(`#${input.getAttribute('aria-describedby')}`);
      expect(about?.textContent).toContain('go to the model provider');
      expect(element.querySelector('.check a')).toBeNull();

      input.click();

      expect(host.checkToggled).toEqual([false]);
    });

    it('says why no card is checked, links to the models and stays a switch', () => {
      const { element, host } = render((h) => h.cardCheckModel.set({ problem: 'No key.' }));
      const input = check(element)!;

      input.click();

      expect(input.disabled).toBe(false);
      expect(host.checkToggled).toEqual([true]);
      expect(element.querySelector('.check a')?.getAttribute('href')).toBe('/settings/ai');
      expect(element.querySelector('.check')?.textContent).toContain('No key.');
    });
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
