import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EditLine, EditLineState, EditLineTools } from './edit-line';

@Component({
  imports: [EditLine],
  template: `
    <app-edit-line
      name="Language"
      [state]="state()"
      [editing]="editing()"
      [removable]="removable()"
      [readonly]="readonly()"
      [fixedTag]="fixedTag()"
      [tools]="tools()"
      (edit)="events.push('edit'); editing.set(true)"
      (closed)="events.push('close ' + $event); editing.set(false)"
      (cancelled)="events.push('cancel'); editing.set(false)"
      (remove)="events.push('remove'); editing.set(false); state.set('removed')"
      (undo)="events.push('undo'); state.set('')"
    >
      <span line class="text">German C1 required</span>
      @if (editing()) {
        <div fields><input class="field" value="German C1" /><textarea></textarea></div>
      }
    </app-edit-line>
    <button type="button" class="outside">Outside</button>
    <button type="button" class="handoff" data-edit-handoff>Add</button>
  `,
})
class Host {
  readonly state = signal<EditLineState>('');
  readonly editing = signal(false);
  readonly removable = signal(true);
  readonly readonly = signal(false);
  readonly fixedTag = signal<string | null>(null);
  readonly tools = signal<EditLineTools | null>(null);
  readonly events: string[] = [];
}

describe('EditLine', () => {
  let fixture: ComponentFixture<Host>;
  let host: Host;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    host = fixture.componentInstance;
    element = fixture.nativeElement;
    document.body.appendChild(element);
    await fixture.whenStable();
  });

  afterEach(() => element.remove());

  const line = () => element.querySelector<HTMLButtonElement>('button.line');
  const button = (text: string) =>
    [...element.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent?.trim() === text,
    );

  it('reads as one button with the text and says it edits', () => {
    expect(line()?.textContent).toContain('German C1 required');
    expect(line()?.querySelector('.sr-only')?.textContent).toBe('. Edit');
    expect(element.querySelector('.tag')).toBeNull();
    expect(element.querySelector('[fields]')).toBeNull();
  });

  it('asks to open on a click and shows the fields with the focus in the first one', async () => {
    line()!.click();
    await fixture.whenStable();

    expect(host.events).toEqual(['edit']);
    expect(line()).toBeNull();
    const group = element.querySelector('[role="group"]');
    expect(group?.getAttribute('aria-label')).toBe('Edit Language');
    expect(document.activeElement).toBe(element.querySelector('input.field'));
    expect(button('Remove')).toBeDefined();
  });

  it('closes on Done and gives the focus back to the line', async () => {
    host.editing.set(true);
    await fixture.whenStable();

    button('Done')!.click();
    await fixture.whenStable();

    expect(host.events).toEqual(['close true']);
    expect(document.activeElement).toBe(line());
  });

  it('cancels on Esc and gives the focus back to the line', async () => {
    host.editing.set(true);
    await fixture.whenStable();

    element
      .querySelector('input.field')!
      .dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await fixture.whenStable();

    expect(host.events).toEqual(['cancel']);
    expect(document.activeElement).toBe(line());
  });

  it('closes when the focus leaves the fields, keeping it where it went', async () => {
    host.editing.set(true);
    await fixture.whenStable();

    const outside = element.querySelector<HTMLButtonElement>('.outside')!;
    outside.focus();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();

    expect(host.events).toEqual(['close false']);
    expect(document.activeElement).toBe(outside);
  });

  it('stays open while the focus moves inside the fields or to a button that takes over', async () => {
    host.editing.set(true);
    await fixture.whenStable();

    element.querySelector('textarea')!.focus();
    element.querySelector<HTMLButtonElement>('.handoff')!.focus();
    await new Promise((resolve) => setTimeout(resolve));

    expect(host.events).toEqual([]);
  });

  it('removes from the fields and offers Undo with the focus on it', async () => {
    host.editing.set(true);
    await fixture.whenStable();

    button('Remove')!.click();
    await fixture.whenStable();

    expect(host.events).toEqual(['remove']);
    expect(line()?.disabled).toBe(true);
    expect(element.querySelector('.item')?.classList).toContain('removed');
    const undo = element.querySelector<HTMLButtonElement>('.undo')!;
    expect(undo.getAttribute('aria-label')).toBe('Undo removing Language');
    expect(document.activeElement).toBe(undo);

    undo.click();
    await fixture.whenStable();
    expect(host.events).toEqual(['remove', 'undo']);
    expect(document.activeElement).toBe(line());
  });

  it.each(['changed', 'new'] as const)('marks a %s item with a bar and its word', async (state) => {
    host.state.set(state);
    await fixture.whenStable();

    expect(element.querySelector('.item')?.classList).toContain(state);
    expect(element.querySelector('.tag .word')?.textContent).toBe(state);
    expect(line()?.querySelector('.sr-only')?.textContent).toBe(`, ${state}. Edit`);
    expect(line()?.classList).toContain('tagged');
  });

  it('offers no Remove when the item cannot be removed', async () => {
    host.removable.set(false);
    host.editing.set(true);
    await fixture.whenStable();

    expect(button('Remove')).toBeUndefined();
  });

  it('shows a read-only line that does not open', async () => {
    host.readonly.set(true);
    host.fixedTag.set('built in');
    await fixture.whenStable();

    expect(line()).toBeNull();
    const fixed = element.querySelector('.line.read-only');
    expect(fixed?.getAttribute('role')).toBe('group');
    expect(fixed?.textContent).toContain('German C1 required');
    expect(element.querySelector('.tag .word')?.textContent).toBe('built in');
  });

  describe('with a pencil and a bin', () => {
    const TOOLS = { change: 'Change keyword Java', remove: 'Remove keyword Java' };
    const tool = (label: string) =>
      element.querySelector<HTMLButtonElement>(`app-icon-button button[aria-label="${label}"]`);

    beforeEach(async () => {
      host.tools.set(TOOLS);
      await fixture.whenStable();
    });

    it('reads as text with a pencil and a bin, not as one button', () => {
      expect(line()).toBeNull();
      expect(element.querySelector('.line.with-tools')?.textContent).toContain(
        'German C1 required',
      );
      expect(tool('Change keyword Java')).not.toBeNull();
      expect(tool('Remove keyword Java')).not.toBeNull();
    });

    it('asks to open with the pencil and gives the focus back to it on Done', async () => {
      tool('Change keyword Java')!.click();
      await fixture.whenStable();
      button('Done')!.click();
      await fixture.whenStable();

      expect(host.events).toEqual(['edit', 'close true']);
      expect(document.activeElement).toBe(tool('Change keyword Java'));
    });

    it('asks to remove with the bin and offers Undo without the tools', async () => {
      tool('Remove keyword Java')!.click();
      await fixture.whenStable();

      expect(host.events).toEqual(['remove']);
      expect(tool('Change keyword Java')).toBeNull();
      expect(document.activeElement).toBe(element.querySelector('.undo'));
    });
  });
});
