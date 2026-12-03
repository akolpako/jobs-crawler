import { Component, signal, viewChild } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { CriteriaPart } from './criteria-part';

@Component({
  imports: [CriteriaPart],
  template: `
    <app-criteria-part
      title="Pluses"
      [hint]="hint()"
      [addLabel]="add()"
      (added)="added = added + 1"
    >
      <div head-extra class="extra">Rule</div>
      <p class="item">Lead scope</p>
    </app-criteria-part>
  `,
})
class Host {
  readonly hint = signal('strongest first');
  readonly add = signal('Add a plus');
  readonly part = viewChild.required(CriteriaPart);
  added = 0;
}

describe('CriteriaPart', () => {
  let fixture: ComponentFixture<Host>;
  let element: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Host);
    element = fixture.nativeElement;
    document.body.appendChild(element);
    await fixture.whenStable();
  });

  afterEach(() => element.remove());

  it('shows a card with the title, the hint and the items under the head', () => {
    const section = element.querySelector('section');
    expect(section?.getAttribute('aria-label')).toBe('Pluses');
    expect(section?.querySelector('.head h3')?.textContent).toBe('Pluses');
    expect(section?.querySelector('.head small')?.textContent).toBe('strongest first');
    expect(section?.querySelector('.head + .extra')?.textContent).toBe('Rule');
    expect(section?.querySelector('.items .item')?.textContent).toBe('Lead scope');
  });

  it('adds with one button in the head, which can take the focus', () => {
    const add = element.querySelector<HTMLButtonElement>('.add')!;
    expect(add.textContent?.trim()).toBe('+ Add a plus');

    add.click();
    expect(fixture.componentInstance.added).toBe(1);

    fixture.componentInstance.part().focusAdd();
    expect(document.activeElement).toBe(add);
  });

  it('has no Add and no hint when they are empty', async () => {
    fixture.componentInstance.add.set('');
    fixture.componentInstance.hint.set('');
    await fixture.whenStable();

    expect(element.querySelector('.add')).toBeNull();
    expect(element.querySelector('.head small')).toBeNull();
  });
});
