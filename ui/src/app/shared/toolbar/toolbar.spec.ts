import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Toolbar } from './toolbar';

@Component({
  imports: [Toolbar],
  template: `
    <app-toolbar
      [segments]="segments"
      [(selected)]="selected"
      [(search)]="search"
      [searchLabel]="searchLabel()"
    >
      <select aria-label="Source">
        <option>all</option>
      </select>
    </app-toolbar>
  `,
})
class Host {
  readonly segments = [
    { id: 'all', label: 'All', count: 251 },
    { id: 'title', label: 'Dropped by title', count: 0 },
    { id: 'blocked', label: 'Blocked company' },
  ];
  readonly selected = signal('all');
  readonly search = signal('');
  readonly searchLabel = signal('Search role or company');
}

describe('Toolbar', () => {
  function render() {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  it('shows the segments with counts and the pressed one', () => {
    const { element } = render();
    const buttons = [...element.querySelectorAll('.seg button')];

    expect(buttons.map((b) => b.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'All 251',
      'Dropped by title 0',
      'Blocked company',
    ]);
    expect(buttons.map((b) => b.getAttribute('aria-pressed'))).toEqual(['true', 'false', 'false']);
  });

  it('presses a segment', () => {
    const { element, fixture } = render();

    element.querySelectorAll<HTMLElement>('.seg button')[2].click();

    expect(fixture.componentInstance.selected()).toBe('blocked');
  });

  it('holds the filters of the page and a search', () => {
    const { element, fixture } = render();
    const search = element.querySelector('input[type=search]') as HTMLInputElement;

    search.value = 'java';
    search.dispatchEvent(new Event('input'));

    expect(element.querySelector('select[aria-label=Source]')).not.toBeNull();
    expect(fixture.componentInstance.search()).toBe('java');
  });

  it('has no search without its label', () => {
    const { element, fixture } = render();
    fixture.componentInstance.searchLabel.set('');
    fixture.detectChanges();

    expect(element.querySelector('input[type=search]')).toBeNull();
  });

  it('leaves out the segments when there are none', () => {
    const fixture = TestBed.createComponent(Toolbar);
    fixture.componentRef.setInput('segments', []);
    fixture.componentRef.setInput('selected', '');
    fixture.componentRef.setInput('searchLabel', 'Search');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.seg')).toBeNull();
    expect(fixture.nativeElement.querySelector('input[type=search]')).not.toBeNull();
  });
});
