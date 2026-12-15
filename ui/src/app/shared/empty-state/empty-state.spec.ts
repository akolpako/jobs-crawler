import { TestBed } from '@angular/core/testing';
import { EmptyState } from './empty-state';

describe('EmptyState', () => {
  it('says the list is empty and offers the way on', () => {
    const fixture = TestBed.createComponent(EmptyState);
    fixture.componentRef.setInput('title', 'Group A is clear');
    fixture.componentRef.setInput('text', '3 left in Group B.');
    fixture.componentRef.setInput('actionLabel', 'Go to Group B');
    let clicked = 0;
    fixture.componentInstance.action.subscribe(() => clicked++);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('h3')?.textContent).toBe('Group A is clear');
    expect(element.querySelector('p')?.textContent).toBe('3 left in Group B.');
    element.querySelector('button')?.click();
    expect(clicked).toBe(1);
  });

  it('shows the title alone', () => {
    const fixture = TestBed.createComponent(EmptyState);
    fixture.componentRef.setInput('title', 'No runs yet');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('p')).toBeNull();
    expect(fixture.nativeElement.querySelector('button')).toBeNull();
  });

  it('offers a second button and tells an empty list from a cleared one', () => {
    const fixture = TestBed.createComponent(EmptyState);
    fixture.componentRef.setInput('title', 'Nothing here yet');
    fixture.componentRef.setInput('kind', 'empty');
    fixture.componentRef.setInput('secondaryLabel', 'Undo: Tech Lead');
    let undone = 0;
    fixture.componentInstance.secondary.subscribe(() => undone++);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;

    expect(element.querySelector('.tick')?.classList).toContain('empty');
    element.querySelector<HTMLButtonElement>('button.secondary')?.click();
    expect(undone).toBe(1);
  });

  it('takes no press on the second button while its request is in flight', () => {
    const fixture = TestBed.createComponent(EmptyState);
    fixture.componentRef.setInput('title', 'Group A is clear');
    fixture.componentRef.setInput('secondaryLabel', 'Undo: Tech Lead');
    fixture.componentRef.setInput('secondaryBusy', true);
    let undone = 0;
    fixture.componentInstance.secondary.subscribe(() => undone++);
    fixture.detectChanges();
    const undo: HTMLButtonElement = fixture.nativeElement.querySelector('button.secondary');

    undo.click();

    expect(undo.getAttribute('aria-disabled')).toBe('true');
    expect(undone).toBe(0);
  });
});
