import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { I18n } from '../../i18n/i18n';
import { expectBusy, expectIdle } from '../../api/write-testing';
import { DraftChanges, SaveBar } from './save-bar';

@Component({
  imports: [SaveBar],
  template: `
    <app-save-bar
      [changes]="changes()"
      [context]="context()"
      saveLabel="Save as version 4"
      [busy]="busy()"
      [holdSave]="hold()"
      [refused]="refused()"
      (save)="events.push('save')"
      (discard)="events.push('discard')"
    >
      <p class="question">Evaluate again?</p>
    </app-save-bar>
  `,
})
class Host {
  readonly changes = signal<DraftChanges>({ changed: 0, added: 0, removed: 0 });
  readonly context = signal('from version 3');
  readonly busy = signal(false);
  readonly hold = signal(false);
  readonly refused = signal(false);
  readonly events: string[] = [];
}

describe('SaveBar', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    element = fixture.nativeElement;
    document.body.append(element);
    await fixture.whenStable();
  });

  afterEach(() => element.remove());

  const button = (text: string) =>
    [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent?.trim() === text,
    )!;

  it('shows nothing while the draft is as saved', () => {
    expect(element.querySelector('[role="region"]')).toBeNull();
    expect(element.querySelector('.question')).toBeNull();
  });

  it('stays after a refused save with nothing changed, without the count and the buttons', async () => {
    host.refused.set(true);
    await fixture.whenStable();

    expect(element.querySelector('.question')?.textContent).toBe('Evaluate again?');
    expect(element.querySelector('.what')).toBeNull();
    expect(element.querySelector('button')).toBeNull();
  });

  it('counts the changes and offers Discard and the save', async () => {
    host.changes.set({ changed: 2, added: 1, removed: 0 });
    await fixture.whenStable();

    expect(element.querySelector('[role="region"]')?.getAttribute('aria-label')).toBe(
      'Unsaved changes',
    );
    expect(element.querySelector('.what')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      '3 unsaved changes 2 changed, 1 new, from version 3',
    );
    expect(element.querySelector('.question')?.textContent).toBe('Evaluate again?');
    expect(element.querySelector('app-save-bar')?.classList).toContain('stuck');

    button('Discard').click();
    button('Save as version 4').click();
    expect(host.events).toEqual(['discard', 'save']);
  });

  it('says one change in the singular', async () => {
    host.changes.set({ changed: 0, added: 0, removed: 1 });
    await fixture.whenStable();

    expect(element.querySelector('.what b')?.textContent).toBe('1 unsaved change');
    expect(element.querySelector('.what span')?.textContent).toBe('1 removed, from version 3');
  });

  it('says only the count when it holds changed items alone and no context', async () => {
    host.context.set('');
    host.changes.set({ changed: 2, added: 0, removed: 0 });
    await fixture.whenStable();

    expect(element.querySelector('.what')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      '2 unsaved changes',
    );
  });

  it('holds the save while a question waits', async () => {
    host.changes.set({ changed: 1, added: 0, removed: 0 });
    host.hold.set(true);
    await fixture.whenStable();

    expect(button('Save as version 4').disabled).toBe(true);
    expectIdle(button('Discard'));
  });

  it('keeps the focus and takes no press on either button while a save runs', async () => {
    host.changes.set({ changed: 1, added: 0, removed: 0 });
    await fixture.whenStable();
    button('Save as version 4').focus();

    host.busy.set(true);
    await fixture.whenStable();
    button('Save as version 4').click();
    button('Discard').click();

    expectBusy(button('Save as version 4'), button('Discard'));
    expect(document.activeElement).toBe(button('Save as version 4'));
    expect(host.events).toEqual([]);
  });

  describe('in Russian', () => {
    beforeEach(() => TestBed.inject(I18n).use('ru'));

    afterEach(() => document.documentElement.setAttribute('lang', 'en'));

    it.each([
      [1, '1 несохранённое изменение'],
      [3, '3 несохранённых изменения'],
      [5, '5 несохранённых изменений'],
    ])('counts %i changes in the form of the number', async (changed, words) => {
      host.changes.set({ changed, added: 0, removed: 0 });
      await fixture.whenStable();

      expect(element.querySelector('.what b')?.textContent).toBe(words);
      expect(button('Отбросить')).toBeDefined();
    });
  });
});
